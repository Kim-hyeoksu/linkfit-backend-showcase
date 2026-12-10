package com.linkfit.linkfit_web.matching;

import com.linkfit.linkfit_web.matching.application.PtScheduleService;
import com.linkfit.linkfit_web.matching.domain.*;
import com.linkfit.linkfit_web.matching.dto.PtScheduleRequestDto;
import com.linkfit.linkfit_web.notification.domain.NotificationRepository;
import com.linkfit.linkfit_web.notification.dto.PushNotificationEvent;
import com.linkfit.linkfit_web.plan.application.WorkoutSessionService;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionRepository;
import com.linkfit.linkfit_web.user.domain.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.*;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.*;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.driver-class-name=org.postgresql.Driver"
}, showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = PtSchedulePostgresTest.TestConfig.class)
@EnabledIfEnvironmentVariable(named = "PT_TEST_DB_URL", matches = "jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/linkfit_pt_test")
class PtSchedulePostgresTest {
    @TestConfiguration
    @EnableAutoConfiguration
    @EntityScan("com.linkfit.linkfit_web")
    @EnableJpaRepositories(basePackages = {"com.linkfit.linkfit_web.matching.domain", "com.linkfit.linkfit_web.user.domain"})
    @EnableJpaAuditing
    @Import(PtScheduleService.class)
    static class TestConfig {
        @Bean Clock ptScheduleClock() {
            return Clock.fixed(Instant.parse("2026-12-01T01:00:00Z"), ZoneId.of("Asia/Seoul"));
        }

        @Bean CommittedEvents committedEvents() {
            return new CommittedEvents();
        }
    }

    static class CommittedEvents {
        final List<PushNotificationEvent> events = new ArrayList<>();

        @TransactionalEventListener
        public void onCommitted(PushNotificationEvent event) {
            events.add(event);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("PT_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> "pt_test");
        registry.add("spring.datasource.password", () -> "");
    }

    @Autowired PtScheduleRepository schedules;
    @Autowired UserRepository users;
    @Autowired TrainerTraineeMatchingRepository matchings;
    @Autowired PtScheduleService service;
    @Autowired EntityManager entityManager;
    @Autowired PlatformTransactionManager transactions;
    @Autowired CommittedEvents committedEvents;
    @MockitoBean NotificationRepository notifications;
    @MockitoBean WorkoutSessionRepository sessions;
    @MockitoBean WorkoutSessionService sessionService;

    private final LocalDate date = LocalDate.of(2026, 12, 1);
    private User trainer;
    private User trainee;

    @BeforeEach
    void setUp() {
        trainer = users.saveAndFlush(User.builder().name("트레이너").userType(UserType.TRAINER).build());
        trainee = users.saveAndFlush(User.builder().name("회원").userType(UserType.TRAINEE).build());
        committedEvents.events.clear();
    }

    private PtSchedule save(String status, LocalDate day, String start, String end) {
        return schedules.saveAndFlush(PtSchedule.builder().trainer(trainer).trainee(trainee).status(status)
                .scheduleDate(day).startTime(LocalTime.parse(start)).endTime(LocalTime.parse(end)).build());
    }

    private boolean overlaps(LocalDate day, String start, String end, Long excluded) {
        return schedules.existsOverlappingSchedule(trainer.getId(), trainee.getId(), day,
                LocalTime.parse(start), LocalTime.parse(end), excluded, date, LocalTime.of(10, 0));
    }

    @ParameterizedTest
    @CsvSource({"10:00,11:00,false", "12:00,13:00,false", "10:30,11:30,true",
            "11:30,12:30,true", "10:30,12:30,true", "11:15,11:45,true", "11:00,12:00,true"})
    void 실제_DB_시간_구간_겹침(String start, String end, boolean expected) {
        save("SCHEDULED", date, "11:00", "12:00");
        assertThat(overlaps(date, start, end, null)).isEqualTo(expected);
    }

    @Test
    void 자기_자신은_충돌에서_제외() {
        PtSchedule schedule = save("SCHEDULED", date, "11:00", "12:00");
        assertThat(overlaps(date, "11:00", "12:00", null)).isTrue();
        assertThat(overlaps(date, "11:00", "12:00", schedule.getId())).isFalse();
    }

    @Test
    void 기존_일정에도_버전_마이그레이션_적용() throws Exception {
        Long id = save("REQUESTED", date, "11:00", "12:00").getId();
        String migration;
        try (var input = new org.springframework.core.io.ClassPathResource(
                "db/migration/V22__add_pt_schedule_version.sql").getInputStream()) {
            migration = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        entityManager.unwrap(org.hibernate.Session.class).doWork(connection -> {
            try (var statement = connection.createStatement()) {
                statement.execute("ALTER TABLE pt_schedule DROP COLUMN version");
                statement.execute(migration);
            }
        });
        entityManager.clear();
        assertThat(schedules.findById(id).orElseThrow().getVersion()).isZero();
    }

    @Test
    void 재제안_시간만_점유하고_원래_시간은_해제() {
        PtSchedule schedule = save("REQUESTED", date, "11:00", "12:00");
        schedule.rePropose(date.plusDays(1), LocalTime.of(14, 0), LocalTime.of(15, 0));
        schedules.flush();
        assertThat(overlaps(date, "11:00", "12:00", null)).isFalse();
        assertThat(overlaps(date.plusDays(1), "14:00", "15:00", null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"REJECTED", "CANCELLED", "EXPIRED"})
    void 비활성_일정은_시간을_점유하지_않음(String status) {
        save(status, date, "11:00", "12:00");
        assertThat(overlaps(date, "11:00", "12:00", null)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"REQUESTED", "RE_PROPOSED"})
    void 아직_DB에서_만료되지_않아도_지난_요청은_충돌_제외(String status) {
        PtSchedule schedule = save("REQUESTED", date, "09:00", "11:00");
        if (status.equals("RE_PROPOSED")) {
            schedule.rePropose(date, LocalTime.of(9, 0), LocalTime.of(11, 0));
            schedules.flush();
        }
        assertThat(overlaps(date, "10:30", "11:30", null)).isFalse();
    }

    @Test
    void 트레이너_또는_회원이_같으면_충돌() {
        save("SCHEDULED", date, "11:00", "12:00");
        assertThat(schedules.existsOverlappingSchedule(trainer.getId(), -1L, date,
                LocalTime.of(11, 0), LocalTime.NOON, null, date, LocalTime.of(10, 0))).isTrue();
        assertThat(schedules.existsOverlappingSchedule(-1L, trainee.getId(), date,
                LocalTime.of(11, 0), LocalTime.NOON, null, date, LocalTime.of(10, 0))).isTrue();
        assertThat(schedules.existsOverlappingSchedule(-1L, -2L, date,
                LocalTime.of(11, 0), LocalTime.NOON, null, date, LocalTime.of(10, 0))).isFalse();
    }

    @Test
    void 횟수는_동일_매칭의_유효_대기와_확정만_계산() {
        PtSchedule pending = save("REQUESTED", date, "11:00", "12:00");
        save("SCHEDULED", date, "12:00", "13:00");
        save("COMPLETED", date, "08:00", "09:00");
        save("REJECTED", date, "13:00", "14:00");
        save("REQUESTED", date, "09:00", "10:00");
        PtSchedule proposed = save("REQUESTED", date.minusDays(1), "14:00", "15:00");
        proposed.rePropose(date.plusDays(1), LocalTime.of(14, 0), LocalTime.of(15, 0));
        User otherTrainer = users.saveAndFlush(User.builder().userType(UserType.TRAINER).build());
        schedules.saveAndFlush(PtSchedule.builder().trainer(otherTrainer).trainee(trainee).status("REQUESTED")
                .scheduleDate(date).startTime(LocalTime.of(15, 0)).endTime(LocalTime.of(16, 0)).build());
        assertThat(schedules.countReservedSchedules(trainer.getId(), trainee.getId(), null, date, LocalTime.of(10, 0)))
                .isEqualTo(3);
        assertThat(schedules.countReservedSchedules(trainer.getId(), trainee.getId(), pending.getId(), date, LocalTime.of(10, 0)))
                .isEqualTo(2);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 저장_후_실패하면_일정과_커밋_후_알림_모두_롤백() {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> matchings.save(TrainerTraineeMatching.builder().trainer(trainer)
                .trainee(trainee).status(MatchingStatus.ACCEPTED).remainingSessions(2).build()));
        long count = schedules.count();
        PtScheduleRequestDto request = PtScheduleRequestDto.builder().trainerId(trainer.getId())
                .individualSchedules(List.of(PtScheduleRequestDto.IndividualScheduleDto.builder().date(date)
                        .startTime(LocalTime.of(11, 0)).endTime(LocalTime.NOON).build())).build();
        try {
            assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                service.requestPtSchedule(trainee.getId(), request);
                throw new IllegalStateException("롤백 확인");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(schedules.count()).isEqualTo(count);
            assertThat(committedEvents.events).isEmpty();
            tx.executeWithoutResult(status -> service.requestPtSchedule(trainee.getId(), request));
            assertThat(schedules.count()).isEqualTo(count + 1);
            assertThat(committedEvents.events).hasSize(1);
        } finally {
            tx.executeWithoutResult(status -> {
                schedules.deleteAll(schedules.findAll().stream()
                        .filter(s -> s.getTrainer().getId().equals(trainer.getId())).toList());
                matchings.deleteAll(matchings.findAll().stream()
                        .filter(m -> m.getTrainer().getId().equals(trainer.getId())).toList());
                users.deleteAllById(List.of(trainer.getId(), trainee.getId()));
            });
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 같은_일정의_동시_승인과_거절은_한쪽만_커밋() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        PtSchedule target = tx.execute(status -> save("REQUESTED", date, "11:00", "12:00"));
        CountDownLatch loaded = new CountDownLatch(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> approve = executor.submit(() -> changeConcurrently(tx, target.getId(), loaded, true));
            Future<String> reject = executor.submit(() -> changeConcurrently(tx, target.getId(), loaded, false));
            assertThat(List.of(approve.get(15, TimeUnit.SECONDS), reject.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("커밋", "충돌");
            PtSchedule stored = schedules.findById(target.getId()).orElseThrow();
            assertThat(stored.getStatus()).isIn("SCHEDULED", "REJECTED");
            assertThat(stored.getVersion()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
            tx.executeWithoutResult(status -> {
                schedules.deleteById(target.getId());
                users.deleteAllById(List.of(trainer.getId(), trainee.getId()));
            });
        }
    }

    private String changeConcurrently(TransactionTemplate tx, Long id, CountDownLatch loaded, boolean approve) {
        try {
            tx.executeWithoutResult(status -> {
                PtSchedule schedule = schedules.findById(id).orElseThrow();
                loaded.countDown();
                try {
                    if (!loaded.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("동시 읽기 대기 초과");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                if (approve) schedule.approve();
                else schedule.reject(null);
            });
            return "커밋";
        } catch (OptimisticLockingFailureException ex) {
            return "충돌";
        }
    }
}
