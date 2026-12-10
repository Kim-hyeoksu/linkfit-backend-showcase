package com.linkfit.linkfit_web.matching;

import com.linkfit.linkfit_web.common.exception.ForbiddenOperationException;
import com.linkfit.linkfit_web.common.exception.ResourceNotFoundException;
import com.linkfit.linkfit_web.matching.application.PtScheduleService;
import com.linkfit.linkfit_web.matching.domain.*;
import com.linkfit.linkfit_web.matching.dto.*;
import com.linkfit.linkfit_web.notification.domain.NotificationRepository;
import com.linkfit.linkfit_web.plan.application.WorkoutSessionService;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionRepository;
import com.linkfit.linkfit_web.user.domain.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PtScheduleServiceTest {
    @Mock PtScheduleRepository schedules;
    @Mock UserRepository users;
    @Mock TrainerTraineeMatchingRepository matchings;
    @Mock NotificationRepository notifications;
    @Mock ApplicationEventPublisher events;
    @Mock WorkoutSessionRepository sessions;
    @Mock WorkoutSessionService sessionService;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-01T01:00:00Z"), ZoneId.of("Asia/Seoul"));
    private final LocalDate date = LocalDate.of(2026, 12, 1);
    private final User trainer = User.builder().id(1L).userType(UserType.TRAINER).name("트레이너").build();
    private final User trainee = User.builder().id(2L).userType(UserType.TRAINEE).name("회원").build();
    private PtScheduleService service;

    @BeforeEach
    void setUp() {
        service = new PtScheduleService(schedules, users, matchings, notifications, events, clock, sessions, sessionService);
    }

    private TrainerTraineeMatching acceptedMatching(Integer remaining) {
        TrainerTraineeMatching matching = TrainerTraineeMatching.builder().trainer(trainer).trainee(trainee)
                .status(MatchingStatus.ACCEPTED).remainingSessions(remaining).build();
        when(matchings.findFirstByTrainerIdAndTraineeIdOrderByCreatedAtDesc(1L, 2L)).thenReturn(Optional.of(matching));
        return matching;
    }

    private void requestUsers() {
        when(users.findById(2L)).thenReturn(Optional.of(trainee));
        when(users.findById(1L)).thenReturn(Optional.of(trainer));
    }

    private PtSchedule schedule(String status) {
        PtSchedule schedule = PtSchedule.builder().id(10L).trainer(trainer).trainee(trainee).status(status)
                .scheduleDate(date).startTime(LocalTime.of(11, 0)).endTime(LocalTime.NOON)
                .reProposedDate(date.plusDays(1)).reProposedStartTime(LocalTime.of(14, 0))
                .reProposedEndTime(LocalTime.of(15, 0)).build();
        when(schedules.findById(10L)).thenReturn(Optional.of(schedule));
        return schedule;
    }

    private PtScheduleRequestDto request(LocalDate day, String start, String end) {
        return PtScheduleRequestDto.builder().trainerId(1L).individualSchedules(List.of(
                PtScheduleRequestDto.IndividualScheduleDto.builder().date(day)
                        .startTime(LocalTime.parse(start)).endTime(LocalTime.parse(end)).build())).build();
    }

    @Test
    void 신청_승인_흐름() {
        requestUsers();
        acceptedMatching(2);
        when(schedules.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(service.requestPtSchedule(2L, request(date, "11:00", "12:00")).getStatus()).isEqualTo("REQUESTED");
        PtSchedule schedule = schedule("REQUESTED");
        assertThat(service.approvePtSchedule(1L, 10L).getStatus()).isEqualTo("SCHEDULED");
        assertThat(schedule.getStartTime()).isEqualTo(LocalTime.of(11, 0));
        verify(events, times(2)).publishEvent(any(Object.class));
    }

    @Test
    void 재제안_수락은_제안_시간을_반영() {
        PtSchedule schedule = schedule("REQUESTED");
        acceptedMatching(2);
        PtScheduleReProposeRequestDto proposal = PtScheduleReProposeRequestDto.builder()
                .reProposedDate(date.plusDays(2)).reProposedStartTime(LocalTime.of(16, 0))
                .reProposedEndTime(LocalTime.of(17, 0)).build();
        service.reProposePtSchedule(1L, 10L, proposal);
        assertThat(schedule.getStatus()).isEqualTo("RE_PROPOSED");
        service.acceptReProposal(2L, 10L);
        assertThat(schedule.getStatus()).isEqualTo("SCHEDULED");
        assertThat(schedule.getScheduleDate()).isEqualTo(date.plusDays(2));
        assertThat(schedule.getStartTime()).isEqualTo(LocalTime.of(16, 0));
        verify(schedules, times(2)).existsOverlappingSchedule(1L, 2L, date.plusDays(2), LocalTime.of(16, 0),
                LocalTime.of(17, 0), 10L, date, LocalTime.of(10, 0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SCHEDULED", "COMPLETED", "CANCELLED", "EXPIRED", "REJECTED", "RE_PROPOSED"})
    void 신청_상태에서만_승인(String status) {
        PtSchedule schedule = schedule(status);
        assertThatThrownBy(() -> service.approvePtSchedule(1L, 10L)).isInstanceOf(IllegalArgumentException.class);
        assertThat(schedule.getStatus()).isEqualTo(status);
        verifyNoInteractions(events, matchings);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SCHEDULED", "COMPLETED", "CANCELLED", "EXPIRED", "REJECTED"})
    void 대기_상태가_아니면_거절_불가(String status) {
        PtSchedule schedule = schedule(status);
        assertThatThrownBy(() -> service.rejectPtSchedule(1L, 10L, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(schedule.getStatus()).isEqualTo(status);
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"REQUESTED", "RE_PROPOSED"})
    void 양측_당사자는_대기_요청_거절_가능(String status) {
        PtSchedule schedule = schedule(status);
        service.rejectPtSchedule(2L, 10L, null);
        assertThat(schedule.getStatus()).isEqualTo("REJECTED");
        verify(events).publishEvent(any(Object.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"approve", "reject", "repropose", "accept", "update"})
    void 타인의_일정_변경_차단(String action) {
        PtSchedule schedule = schedule("REQUESTED");
        assertThatThrownBy(() -> {
            switch (action) {
                case "approve" -> service.approvePtSchedule(99L, 10L);
                case "reject" -> service.rejectPtSchedule(99L, 10L, null);
                case "repropose" -> service.reProposePtSchedule(99L, 10L, null);
                case "accept" -> service.acceptReProposal(99L, 10L);
                default -> service.updateSchedule(99L, 10L, null);
            }
        }).isInstanceOf(ForbiddenOperationException.class);
        assertThat(schedule.getStatus()).isEqualTo("REQUESTED");
        verifyNoInteractions(events, matchings);
    }

    @ParameterizedTest
    @CsvSource({"09:00,10:00", "10:00,11:00", "11:00,11:00", "12:00,11:00"})
    void 과거_현재_역전_시간_신청_차단(String start, String end) {
        requestUsers();
        acceptedMatching(null);
        assertThatThrownBy(() -> service.requestPtSchedule(2L, request(date, start, end)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(schedules, never()).saveAll(anyList());
        verifyNoInteractions(events);
    }

    @Test
    void 지난_날짜는_신청_불가() {
        requestUsers();
        acceptedMatching(null);
        assertThatThrownBy(() -> service.requestPtSchedule(2L, request(date.minusDays(1), "11:00", "12:00")))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(schedules, events);
    }

    @Test
    void 자정_경계는_고정된_한국_시간으로_검증() {
        service = new PtScheduleService(schedules, users, matchings, notifications, events,
                Clock.fixed(Instant.parse("2026-12-01T15:00:00Z"), ZoneId.of("Asia/Seoul")), sessions, sessionService);
        requestUsers();
        acceptedMatching(null);
        assertThatThrownBy(() -> service.requestPtSchedule(2L, request(date, "23:00", "23:59")))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(schedules, events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"approve", "reject", "accept", "repropose"})
    void 목록_조회_없이도_만료_요청_변경_차단(String action) {
        PtSchedule schedule = schedule(action.equals("accept") ? "RE_PROPOSED" : "REQUESTED");
        if (action.equals("accept")) {
            schedule = PtSchedule.builder().id(10L).trainer(trainer).trainee(trainee).status("RE_PROPOSED")
                    .scheduleDate(date.plusDays(1)).startTime(LocalTime.NOON).endTime(LocalTime.of(13, 0))
                    .reProposedDate(date).reProposedStartTime(LocalTime.of(10, 0)).reProposedEndTime(LocalTime.of(11, 0)).build();
            when(schedules.findById(10L)).thenReturn(Optional.of(schedule));
        } else {
            schedule.updateStatus("SCHEDULED");
            schedule.update(date, LocalTime.of(10, 0), LocalTime.of(11, 0));
            schedule.updateStatus("REQUESTED");
        }
        if (!action.equals("reject")) acceptedMatching(null);
        String original = schedule.getStatus();
        assertThatThrownBy(() -> {
            switch (action) {
                case "approve" -> service.approvePtSchedule(1L, 10L);
                case "reject" -> service.rejectPtSchedule(2L, 10L, null);
                case "accept" -> service.acceptReProposal(2L, 10L);
                default -> service.reProposePtSchedule(1L, 10L, PtScheduleReProposeRequestDto.builder()
                        .reProposedDate(date.plusDays(1)).reProposedStartTime(LocalTime.NOON)
                        .reProposedEndTime(LocalTime.of(13, 0)).build());
            }
        }).isInstanceOf(IllegalArgumentException.class);
        assertThat(schedule.getStatus()).isEqualTo(original);
        verifyNoInteractions(events);
    }

    @Test
    void 일괄_신청_내부_충돌은_저장_전에_차단() {
        requestUsers();
        acceptedMatching(null);
        PtScheduleRequestDto request = request(date, "11:00", "12:00");
        request.setIndividualSchedules(List.of(request.getIndividualSchedules().get(0),
                request(date, "11:30", "12:30").getIndividualSchedules().get(0)));
        assertThatThrownBy(() -> service.requestPtSchedule(2L, request)).hasMessageContaining("일정끼리");
        verify(schedules, never()).saveAll(anyList());
        verifyNoInteractions(events);
    }

    @Test
    void 일괄_신청_연속_시간은_허용() {
        requestUsers();
        acceptedMatching(2);
        when(schedules.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        PtScheduleRequestDto request = request(date, "11:00", "12:00");
        request.setIndividualSchedules(List.of(request.getIndividualSchedules().get(0),
                request(date, "12:00", "13:00").getIndividualSchedules().get(0)));
        service.requestPtSchedule(2L, request);
        verify(schedules).saveAll(argThat(list -> ((List<?>) list).size() == 2));
    }

    @Test
    void 대기와_확정_예약을_합쳐_잔여_횟수_초과_차단() {
        requestUsers();
        acceptedMatching(2);
        when(schedules.countReservedSchedules(1L, 2L, null, date, LocalTime.of(10, 0))).thenReturn(2L);
        assertThatThrownBy(() -> service.requestPtSchedule(2L, request(date, "11:00", "12:00")))
                .hasMessageContaining("남은 PT 횟수");
        verify(schedules, never()).saveAll(anyList());
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"approve", "accept"})
    void 확정_시점에_시간_충돌_재검증(String action) {
        PtSchedule schedule = schedule(action.equals("approve") ? "REQUESTED" : "RE_PROPOSED");
        acceptedMatching(null);
        when(schedules.existsOverlappingSchedule(eq(1L), eq(2L), any(), any(), any(), eq(10L), any(), any())).thenReturn(true);
        String original = schedule.getStatus();
        assertThatThrownBy(() -> {
            if (action.equals("approve")) service.approvePtSchedule(1L, 10L);
            else service.acceptReProposal(2L, 10L);
        }).hasMessageContaining("시간대");
        assertThat(schedule.getStatus()).isEqualTo(original);
        verifyNoInteractions(events);
    }

    @Test
    void 종료된_매칭에서는_승인_불가() {
        PtSchedule schedule = schedule("REQUESTED");
        acceptedMatching(null).terminate();
        assertThatThrownBy(() -> service.approvePtSchedule(1L, 10L)).isInstanceOf(ForbiddenOperationException.class);
        assertThat(schedule.getStatus()).isEqualTo("REQUESTED");
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"09:00", "10:00", "16:00"})
    void 잘못된_재제안_시간은_원래_신청을_유지(String start) {
        PtSchedule schedule = schedule("REQUESTED");
        acceptedMatching(null);
        assertThatThrownBy(() -> service.reProposePtSchedule(1L, 10L, PtScheduleReProposeRequestDto.builder()
                .reProposedDate(date).reProposedStartTime(LocalTime.parse(start))
                .reProposedEndTime(LocalTime.of(15, 0)).build())).isInstanceOf(IllegalArgumentException.class);
        assertThat(schedule.getStatus()).isEqualTo("REQUESTED");
        verifyNoInteractions(events);
    }

    @Test
    void 재제안_필드가_누락되면_확정_불가() {
        PtSchedule broken = PtSchedule.builder().id(10L).trainer(trainer).trainee(trainee).status("RE_PROPOSED").build();
        when(schedules.findById(10L)).thenReturn(Optional.of(broken));
        acceptedMatching(null);
        assertThatThrownBy(() -> service.acceptReProposal(2L, 10L)).isInstanceOf(IllegalArgumentException.class);
        assertThat(broken.getStatus()).isEqualTo("RE_PROPOSED");
        verifyNoInteractions(events);
    }

    @Test
    void 트레이너_직접_등록에도_역할과_매칭_검증() {
        when(users.findById(1L)).thenReturn(Optional.of(trainee));
        when(users.findById(2L)).thenReturn(Optional.of(trainee));
        PtScheduleCreationRequestDto request = PtScheduleCreationRequestDto.builder().traineeId(2L).build();
        assertThatThrownBy(() -> service.createSchedules(1L, request)).isInstanceOf(ForbiddenOperationException.class);
        verifyNoInteractions(schedules, events, matchings);
    }

    @Test
    void 트레이너_직접_등록도_잔여_횟수_제한() {
        requestUsers();
        acceptedMatching(0);
        PtScheduleCreationRequestDto request = PtScheduleCreationRequestDto.builder().traineeId(2L)
                .individualSchedules(List.of(PtScheduleCreationRequestDto.IndividualScheduleDto.builder()
                        .date(date).startTime(LocalTime.of(11, 0)).endTime(LocalTime.NOON).build())).build();
        assertThatThrownBy(() -> service.createSchedules(1L, request)).hasMessageContaining("남은 PT 횟수");
        verify(schedules, never()).saveAll(anyList());
    }

    @Test
    void 일반_수정에서도_자기_자신_제외_충돌_검사() {
        PtSchedule schedule = schedule("SCHEDULED");
        acceptedMatching(null);
        PtScheduleUpdateRequestDto request = new PtScheduleUpdateRequestDto();
        org.springframework.test.util.ReflectionTestUtils.setField(request, "scheduleDate", date.plusDays(1));
        org.springframework.test.util.ReflectionTestUtils.setField(request, "startTime", LocalTime.NOON);
        org.springframework.test.util.ReflectionTestUtils.setField(request, "endTime", LocalTime.of(13, 0));
        service.updateSchedule(1L, 10L, request);
        assertThat(schedule.getScheduleDate()).isEqualTo(date.plusDays(1));
        verify(schedules).existsOverlappingSchedule(1L, 2L, date.plusDays(1), LocalTime.NOON,
                LocalTime.of(13, 0), 10L, date, LocalTime.of(10, 0));
    }

    @Test
    void 거절_사유_길이_초과는_저장_전_차단() {
        PtSchedule schedule = schedule("REQUESTED");
        assertThatThrownBy(() -> service.rejectPtSchedule(1L, 10L,
                PtScheduleRejectRequestDto.builder().rejectReason("가".repeat(501)).build()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(schedule.getStatus()).isEqualTo("REQUESTED");
        verifyNoInteractions(events);
    }

    @Test
    void 존재하지_않는_일정() {
        assertThatThrownBy(() -> service.approvePtSchedule(1L, 999L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(events);
    }

    @Test
    void 만료_처리는_제안_시간_기준이며_반복_알림_없음() {
        PtSchedule expired = PtSchedule.builder().trainer(trainer).trainee(trainee).status("RE_PROPOSED")
                .scheduleDate(date.plusDays(1)).startTime(LocalTime.NOON).endTime(LocalTime.of(13, 0))
                .reProposedDate(date).reProposedStartTime(LocalTime.of(10, 0)).reProposedEndTime(LocalTime.of(11, 0)).build();
        PtSchedule future = PtSchedule.builder().trainer(trainer).trainee(trainee).status("RE_PROPOSED")
                .scheduleDate(date.minusDays(1)).startTime(LocalTime.NOON).endTime(LocalTime.of(13, 0))
                .reProposedDate(date.plusDays(1)).reProposedStartTime(LocalTime.NOON).reProposedEndTime(LocalTime.of(13, 0)).build();
        service.expireOutdatedSchedules(List.of(expired, future));
        service.expireOutdatedSchedules(List.of(expired, future));
        assertThat(expired.getStatus()).isEqualTo("EXPIRED");
        assertThat(future.getStatus()).isEqualTo("RE_PROPOSED");
        verify(events, times(2)).publishEvent(any(Object.class));
        verify(schedules).saveAll(List.of(expired));
    }
}
