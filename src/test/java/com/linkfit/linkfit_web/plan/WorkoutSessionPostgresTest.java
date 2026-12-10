package com.linkfit.linkfit_web.plan;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.linkfit.linkfit_web.common.exception.ResourceNotFoundException;
import com.linkfit.linkfit_web.exercise.domain.BodyPart;
import com.linkfit.linkfit_web.exercise.domain.Exercise;
import com.linkfit.linkfit_web.exercise.domain.ExerciseRepository;
import com.linkfit.linkfit_web.matching.domain.MatchingStatus;
import com.linkfit.linkfit_web.matching.domain.PtSchedule;
import com.linkfit.linkfit_web.matching.domain.PtScheduleRepository;
import com.linkfit.linkfit_web.matching.domain.TrainerTraineeMatching;
import com.linkfit.linkfit_web.matching.domain.TrainerTraineeMatchingRepository;
import com.linkfit.linkfit_web.notification.application.FcmService;
import com.linkfit.linkfit_web.notification.application.NotificationEventListener;
import com.linkfit.linkfit_web.notification.domain.Notification;
import com.linkfit.linkfit_web.notification.domain.NotificationRepository;
import com.linkfit.linkfit_web.notification.domain.NotificationType;
import com.linkfit.linkfit_web.plan.application.WorkoutSessionService;
import com.linkfit.linkfit_web.plan.domain.Plan;
import com.linkfit.linkfit_web.plan.domain.PlanRepository;
import com.linkfit.linkfit_web.plan.domain.SessionSetStatus;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionExerciseRepository;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionRepository;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionSetRepository;
import com.linkfit.linkfit_web.plan.dto.SyncSessionRequest;
import com.linkfit.linkfit_web.plan.dto.WorkoutSessionResponse;
import com.linkfit.linkfit_web.user.domain.User;
import com.linkfit.linkfit_web.user.domain.UserRepository;
import com.linkfit.linkfit_web.user.domain.UserType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.driver-class-name=org.postgresql.Driver"
}, showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = WorkoutSessionPostgresTest.TestConfig.class)
@EnabledIfEnvironmentVariable(named = "PT_TEST_DB_URL", matches = "jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/linkfit_pt_test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext
class WorkoutSessionPostgresTest {

    private static final long UNKNOWN_EXERCISE_ID = Long.MAX_VALUE;
    private final ObjectMapper json = JsonMapper.builder().findAndAddModules().build();

    @TestConfiguration
    @EntityScan("com.linkfit.linkfit_web")
    @EnableJpaRepositories(basePackageClasses = {
            PlanRepository.class, ExerciseRepository.class, PtScheduleRepository.class,
            UserRepository.class, NotificationRepository.class
    })
    @EnableJpaAuditing
    @EnableAsync
    @Import({WorkoutSessionService.class, NotificationEventListener.class})
    static class TestConfig {
        @Bean
        DeferredExecutor taskExecutor() {
            return new DeferredExecutor();
        }
    }

    static class DeferredExecutor implements Executor {
        final Queue<Runnable> pending = new ConcurrentLinkedQueue<>();

        @Override
        public void execute(Runnable task) {
            pending.add(task);
        }

        void runNext() throws Exception {
            assertThat(pending).hasSize(1);
            CompletableFuture.runAsync(pending.remove()).get(10, TimeUnit.SECONDS);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("PT_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> "pt_test");
        registry.add("spring.datasource.password", () -> "");
    }

    @Autowired WorkoutSessionService service;
    @Autowired WorkoutSessionRepository sessions;
    @Autowired WorkoutSessionExerciseRepository sessionExercises;
    @Autowired WorkoutSessionSetRepository sessionSets;
    @Autowired PlanRepository plans;
    @Autowired ExerciseRepository exercises;
    @Autowired UserRepository users;
    @Autowired PtScheduleRepository schedules;
    @Autowired TrainerTraineeMatchingRepository matchings;
    @Autowired NotificationRepository notifications;
    @Autowired PlatformTransactionManager transactions;
    @Autowired DeferredExecutor executor;
    @MockitoBean FcmService fcmService;

    private User trainee;
    private Plan plan;
    private PtSchedule schedule;
    private TrainerTraineeMatching matching;
    private Exercise firstExercise;
    private Exercise secondExercise;

    @BeforeEach
    void setUp() {
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            User trainer = users.save(User.builder().name("트레이너").userType(UserType.TRAINER).build());
            trainee = users.save(User.builder().name("회원").userType(UserType.TRAINEE).build());
            plan = plans.save(Plan.builder().user(trainee).title("운동 플랜").build());
            schedule = schedules.save(PtSchedule.builder().trainer(trainer).trainee(trainee)
                    .status("SCHEDULED").scheduleDate(LocalDate.of(2026, 12, 1))
                    .startTime(LocalTime.of(10, 0)).endTime(LocalTime.of(11, 0)).build());
            matching = matchings.save(TrainerTraineeMatching.builder().trainer(trainer).trainee(trainee)
                    .status(MatchingStatus.ACCEPTED).remainingSessions(5).build());
            firstExercise = saveExercise("벤치 프레스");
            secondExercise = saveExercise("푸시업");
        });
    }

    @Test
    void 운동과_PT_상태가_커밋된_뒤에만_알림을_처리한다() throws Exception {
        SyncSessionRequest request = request(schedule.getId(), secondExercise.getId());
        long notificationCount = notifications.count();

        WorkoutSessionResponse response = new TransactionTemplate(transactions).execute(transaction -> {
            WorkoutSessionResponse saved = service.syncSession(request, trainee.getId());
            assertThat(executor.pending).isEmpty();
            assertThat(notifications.count()).isEqualTo(notificationCount);
            verifyNoInteractions(fcmService);
            return saved;
        });

        assertThat(sessions.findById(response.getId())).isPresent();
        assertThat(response.getExercises()).hasSize(2);
        assertThat(sessionSets.findBySessionExerciseWorkoutSessionIdOrderBySessionExerciseIdAscSetOrderAsc(response.getId()))
                .extracting(set -> set.getStatus())
                .containsExactly(SessionSetStatus.COMPLETED, SessionSetStatus.SKIPPED, SessionSetStatus.COMPLETED);
        assertThat(plans.findById(plan.getId()).orElseThrow().getLastCompletedAt()).isNotNull();
        assertThat(schedules.findById(schedule.getId()).orElseThrow().getStatus()).isEqualTo("COMPLETED");
        assertThat(matchings.findById(matching.getId()).orElseThrow().getRemainingSessions()).isEqualTo(4);
        assertThat(notifications.count()).isEqualTo(notificationCount);

        executor.runNext();

        List<Notification> traineeNotifications = notifications.findByUserIdOrderByCreatedAtDesc(
                trainee.getId(), PageRequest.of(0, 2)).getContent();
        assertThat(traineeNotifications).hasSize(1);
        Notification notification = traineeNotifications.get(0);
        assertThat(notifications.count()).isEqualTo(notificationCount + 1);
        assertThat(notification.getType()).isEqualTo(NotificationType.WORKOUT);
        assertThat(notification.getDeepLink()).isEqualTo("/workout/sessions/" + response.getId() + "/complete");
        verify(fcmService).sendPushNotification(trainee.getId(), notification.getId(), notification.getTitle(),
                notification.getBody(), notification.getDeepLink());
    }

    @Test
    void 이후_운동을_찾지_못하면_저장과_PT_상태를_롤백하고_알림을_실행하지_않는다() throws Exception {
        SyncSessionRequest request = request(schedule.getId(), UNKNOWN_EXERCISE_ID);
        List<Long> before = persistedCounts();

        assertThatThrownBy(() -> service.syncSession(request, trainee.getId()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercise not found: " + UNKNOWN_EXERCISE_ID);

        assertThat(persistedCounts()).isEqualTo(before);
        assertThat(plans.findById(plan.getId()).orElseThrow().getLastCompletedAt()).isNull();
        assertThat(schedules.findById(schedule.getId()).orElseThrow().getStatus()).isEqualTo("SCHEDULED");
        assertThat(matchings.findById(matching.getId()).orElseThrow().getRemainingSessions()).isEqualTo(5);
        assertThat(executor.pending).isEmpty();
        verifyNoInteractions(fcmService);
    }

    @Test
    void 개인_운동을_저장하면_PT_상태와_알림이_변경되지_않는다() throws Exception {
        long notificationCount = notifications.count();
        WorkoutSessionResponse response = service.syncSession(request(null, secondExercise.getId()), trainee.getId());

        assertThat(sessions.findById(response.getId())).isPresent();
        assertThat(response.getExercises()).hasSize(2);
        assertThat(schedules.findById(schedule.getId()).orElseThrow().getStatus()).isEqualTo("SCHEDULED");
        assertThat(matchings.findById(matching.getId()).orElseThrow().getRemainingSessions()).isEqualTo(5);
        assertThat(notifications.count()).isEqualTo(notificationCount);
        assertThat(executor.pending).isEmpty();
        verifyNoInteractions(fcmService);
    }

    @Test
    void 푸시가_꺼져_있어도_PT_완료_인앱_알림을_저장한다() throws Exception {
        trainee.updatePushEnabled(false);
        users.save(trainee);
        long notificationCount = notifications.count();

        service.syncSession(request(schedule.getId(), secondExercise.getId()), trainee.getId());
        executor.runNext();

        assertThat(notifications.count()).isEqualTo(notificationCount + 1);
        verifyNoInteractions(fcmService);
    }

    private List<Long> persistedCounts() {
        return List.of(sessions.count(), sessionExercises.count(), sessionSets.count(), notifications.count());
    }

    private Exercise saveExercise(String name) {
        return exercises.save(Exercise.builder().name(name).category("근력").bodyPart(BodyPart.CHEST).build());
    }

    private SyncSessionRequest request(Long scheduleId, Long secondExerciseId) throws JsonProcessingException {
        return json.readValue("""
                {
                  "planId": %d,
                  "ptScheduleId": %s,
                  "startedAt": "2026-12-01T01:00:00Z",
                  "endedAt": "2026-12-01T02:00:00Z",
                  "exercises": [
                    {
                      "tempId": "exercise-1", "exerciseId": %d, "orderIndex": 0,
                      "sets": [
                        {"tempId": "set-1", "setOrder": 1, "reps": 10, "weight": 30, "status": "COMPLETED"},
                        {"tempId": "set-2", "setOrder": 2, "status": "SKIPPED"}
                      ]
                    },
                    {
                      "tempId": "exercise-2", "exerciseId": %d, "orderIndex": 1,
                      "sets": [{"tempId": "set-3", "setOrder": 1, "reps": 15, "status": "COMPLETED"}]
                    }
                  ]
                }
                """.formatted(plan.getId(), scheduleId, firstExercise.getId(), secondExerciseId), SyncSessionRequest.class);
    }
}
