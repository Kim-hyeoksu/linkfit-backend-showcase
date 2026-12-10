package com.linkfit.linkfit_web.matching.application;

import com.linkfit.linkfit_web.common.exception.ForbiddenOperationException;
import com.linkfit.linkfit_web.common.exception.ResourceNotFoundException;
import com.linkfit.linkfit_web.matching.domain.PtSchedule;
import com.linkfit.linkfit_web.matching.domain.PtScheduleRepository;
import com.linkfit.linkfit_web.matching.domain.TrainerTraineeMatching;
import com.linkfit.linkfit_web.matching.domain.TrainerTraineeMatchingRepository;
import com.linkfit.linkfit_web.matching.domain.MatchingStatus;
import com.linkfit.linkfit_web.matching.dto.PtScheduleCreationRequestDto;
import com.linkfit.linkfit_web.matching.dto.PtScheduleUpdateRequestDto;
import com.linkfit.linkfit_web.matching.dto.PtScheduleResponseDto;
// PT 일정 상세 조회를 위한 DTO를 임포트합니다.
import com.linkfit.linkfit_web.matching.dto.PtScheduleDetailResponseDto;
import com.linkfit.linkfit_web.notification.domain.NotificationRepository;
import com.linkfit.linkfit_web.notification.dto.PushNotificationEvent;
import com.linkfit.linkfit_web.user.domain.User;
import com.linkfit.linkfit_web.user.domain.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PtScheduleService {

    private final PtScheduleRepository ptScheduleRepository;
    private final UserRepository userRepository;
    private final TrainerTraineeMatchingRepository matchingRepository;
    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock ptScheduleClock;
    
    // PT 일정 상세 조회를 위해 운동 세션 관련 Repository 및 Service 의존성을 주입합니다.
    private final com.linkfit.linkfit_web.plan.domain.WorkoutSessionRepository workoutSessionRepository;
    private final com.linkfit.linkfit_web.plan.application.WorkoutSessionService workoutSessionService;

    /**
     * 트레이너가 회원의 PT 일정을 개별 혹은 일괄 반복으로 등록합니다.
     */
    @Transactional
    public void createSchedules(Long trainerId, PtScheduleCreationRequestDto request) {
        User trainer = userRepository.findById(trainerId)
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 트레이너입니다."));

        User trainee = userRepository.findById(request.getTraineeId())
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 회원입니다."));

        TrainerTraineeMatching matching = validateMatching(trainer, trainee);
        LocalDateTime now = LocalDateTime.now(ptScheduleClock);

        if (request.getIndividualSchedules() == null || request.getIndividualSchedules().isEmpty()) {
            throw new IllegalArgumentException("등록할 PT 일정 정보를 1개 이상 입력해 주세요.");
        }

        List<PtSchedule> schedulesToSave = new ArrayList<>();
        for (PtScheduleCreationRequestDto.IndividualScheduleDto dto : request.getIndividualSchedules()) {
            if (dto == null) {
                throw new IllegalArgumentException("일정 항목은 필수입니다.");
            }
            validateTime(dto.getDate(), dto.getStartTime(), dto.getEndTime(), now);
            validateBatchOverlap(schedulesToSave, dto.getDate(), dto.getStartTime(), dto.getEndTime());
            // 🛡️ 동시간대 중복/오버랩 일정 존재 여부 사전 검증
            boolean isOverlapped = ptScheduleRepository.existsOverlappingSchedule(
                    trainer.getId(),
                    trainee.getId(),
                    dto.getDate(),
                    dto.getStartTime(),
                    dto.getEndTime(), null, now.toLocalDate(), now.toLocalTime()
            );
            if (isOverlapped) {
                String formattedTime = dto.getStartTime().toString().substring(0, 5);
                throw new IllegalArgumentException(
                        dto.getDate() + " (" + formattedTime + ") 시간대에 이미 예약되거나 요청 대기 중인 일정이 존재합니다."
                );
            }

            schedulesToSave.add(PtSchedule.builder()
                    .trainer(trainer)
                    .trainee(trainee)
                    .scheduleDate(dto.getDate())
                    .startTime(dto.getStartTime())
                    .endTime(dto.getEndTime())
                    .status("SCHEDULED")
                    .build());
        }

        validateCapacity(matching, schedulesToSave.size(), null, now);
        if (!schedulesToSave.isEmpty()) {
            ptScheduleRepository.saveAll(schedulesToSave);
        }
    }

    /**
     * 트레이너의 필터링된 PT 스케줄 목록을 조회합니다.
     */
    @Transactional
    public List<PtScheduleResponseDto> getTrainerSchedules(Long trainerId, LocalDate scheduleDate, LocalDate startDate, LocalDate endDate, Long traineeId, String searchQuery) {
        cleanupOldInactiveSchedules();
        java.util.Map<Long, String> realNameMap = getTraineeRealNameMapByTrainer(trainerId);
        return ptScheduleRepository.findTrainerSchedulesFiltered(trainerId, scheduleDate, startDate, endDate, traineeId, searchQuery)
                .stream()
                .map(schedule -> convertToDto(schedule, realNameMap))
                .collect(Collectors.toList());
    }

    /**
     * 🔒 회원의 필터링된 PT 스케줄 목록을 조회합니다.
     */
    @Transactional
    public List<PtScheduleResponseDto> getTraineeSchedules(Long traineeId, LocalDate startDate, LocalDate endDate) {
        cleanupOldInactiveSchedules();
        return ptScheduleRepository.findTraineeSchedulesFiltered(traineeId, startDate, endDate)
                .stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    /**
     * 트레이너의 모든 PT 스케줄 목록을 조회합니다.
     */
    public List<PtScheduleResponseDto> getTrainerSchedules(Long trainerId) {
        return getTrainerSchedules(trainerId, null, null, null, null, null);
    }

    /**
     * 트레이너의 오늘 PT 스케줄 목록을 조회합니다. (미완료 예약 우선, 완료 수업 후순위 정렬)
     */
    public List<PtScheduleResponseDto> getTodayTrainerSchedules(Long trainerId) {
        LocalDate today = LocalDate.now();
        java.util.Map<Long, String> realNameMap = getTraineeRealNameMapByTrainer(trainerId);
        return ptScheduleRepository.findTodayTrainerSchedulesWithCustomOrder(trainerId, today)
                .stream()
                .map(schedule -> convertToDto(schedule, realNameMap))
                .collect(Collectors.toList());
    }

    /**
     * PT 스케줄 일정을 삭제합니다.
     */
    @Transactional
    public void deleteSchedule(Long trainerId, Long scheduleId) {
        PtSchedule schedule = ptScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 일정입니다."));

        if (!schedule.getTrainer().getId().equals(trainerId)) {
            throw new ForbiddenOperationException("해당 일정을 삭제할 권한이 없습니다.");
        }

        // 해당 PT 일정과 매핑된 WorkoutSession이 존재하는 경우, 외래키 참조 해제 (FK 위반 방지)
        workoutSessionRepository.findByPtScheduleId(scheduleId)
                .ifPresent(com.linkfit.linkfit_web.plan.domain.WorkoutSession::detachPtSchedule);

        // 이미 완료(COMPLETED)되었던 일정을 삭제할 경우, 차감했던 PT 횟수 1회 복구
        if ("COMPLETED".equals(schedule.getStatus())) {
            TrainerTraineeMatching matching = matchingRepository
                    .findByTrainerIdAndTraineeIdAndStatus(trainerId, schedule.getTrainee().getId(), MatchingStatus.ACCEPTED)
                    .orElse(null);
            if (matching != null && matching.getRemainingSessions() != null) {
                matching.updateMatchingInfo(null, null, matching.getRemainingSessions() + 1);
            }
        }

        ptScheduleRepository.delete(schedule);
    }

    /**
     * PT 일정의 날짜 및 시각을 수정합니다. (해당 일정의 트레이너만 가능)
     */
    @Transactional
    public void updateSchedule(Long trainerId, Long scheduleId, PtScheduleUpdateRequestDto request) {
        // 일정 존재 여부 검증
        PtSchedule schedule = ptScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 PT 일정입니다."));

        // 담당 트레이너만 수정할 수 있도록 권한 검증
        if (!schedule.getTrainer().getId().equals(trainerId)) {
            throw new ForbiddenOperationException("해당 PT 일정을 수정할 권한이 없습니다.");
        }

        schedule.requireStatus("SCHEDULED");
        LocalDateTime now = LocalDateTime.now(ptScheduleClock);
        validateMatching(schedule.getTrainer(), schedule.getTrainee());
        validateTime(request.getScheduleDate(), request.getStartTime(), request.getEndTime(), now);
        validateOverlap(schedule, request.getScheduleDate(), request.getStartTime(), request.getEndTime(), now);
        schedule.update(request.getScheduleDate(), request.getStartTime(), request.getEndTime());
    }

    private TrainerTraineeMatching validateMatching(User trainer, User trainee) {
        if (trainer.getUserType() != com.linkfit.linkfit_web.user.domain.UserType.TRAINER
                || trainee.getUserType() != com.linkfit.linkfit_web.user.domain.UserType.TRAINEE) {
            throw new ForbiddenOperationException("트레이너와 회원의 역할을 확인해 주세요.");
        }
        TrainerTraineeMatching matching = matchingRepository
                .findFirstByTrainerIdAndTraineeIdOrderByCreatedAtDesc(trainer.getId(), trainee.getId())
                .orElseThrow(() -> new ForbiddenOperationException("매칭된 트레이너가 아닙니다."));
        if (matching.getStatus() != MatchingStatus.ACCEPTED) {
            throw new ForbiddenOperationException("매칭이 수락된 상태에서만 일정을 처리할 수 있습니다.");
        }
        return matching;
    }

    private void validateTime(LocalDate date, LocalTime start, LocalTime end, LocalDateTime now) {
        if (date == null || start == null || end == null) {
            throw new IllegalArgumentException("날짜와 시작·종료 시간은 필수입니다.");
        }
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("종료 시간은 시작 시간보다 늦어야 합니다.");
        }
        if (!LocalDateTime.of(date, start).isAfter(now)) {
            throw new IllegalArgumentException("이미 시작되었거나 만료된 일정은 처리할 수 없습니다.");
        }
    }

    private void validateBatchOverlap(List<PtSchedule> schedules, LocalDate date, LocalTime start, LocalTime end) {
        boolean overlaps = schedules.stream().anyMatch(s -> s.getScheduleDate().equals(date)
                && s.getStartTime().isBefore(end) && s.getEndTime().isAfter(start));
        if (overlaps) {
            throw new IllegalArgumentException("요청에 포함된 일정끼리 시간이 겹칩니다.");
        }
    }

    private void validateOverlap(PtSchedule schedule, LocalDate date, LocalTime start, LocalTime end, LocalDateTime now) {
        if (ptScheduleRepository.existsOverlappingSchedule(schedule.getTrainer().getId(), schedule.getTrainee().getId(),
                date, start, end, schedule.getId(), now.toLocalDate(), now.toLocalTime())) {
            throw new IllegalArgumentException("해당 시간대에 이미 예약되거나 요청 대기 중인 일정이 존재합니다.");
        }
    }

    private void validateCapacity(TrainerTraineeMatching matching, int additions, Long excludedId, LocalDateTime now) {
        Integer remaining = matching.getRemainingSessions();
        if (remaining == null) {
            return;
        }
        long reserved = ptScheduleRepository.countReservedSchedules(matching.getTrainer().getId(),
                matching.getTrainee().getId(), excludedId, now.toLocalDate(), now.toLocalTime());
        if (reserved + additions > remaining) {
            throw new IllegalArgumentException("대기·확정 일정을 포함한 예약 수가 남은 PT 횟수를 초과합니다.");
        }
    }

    private void validateConfirmation(PtSchedule schedule) {
        LocalDateTime now = LocalDateTime.now(ptScheduleClock);
        TrainerTraineeMatching matching = validateMatching(schedule.getTrainer(), schedule.getTrainee());
        validateTime(schedule.getEffectiveDate(), schedule.getEffectiveStartTime(), schedule.getEffectiveEndTime(), now);
        validateOverlap(schedule, schedule.getEffectiveDate(), schedule.getEffectiveStartTime(), schedule.getEffectiveEndTime(), now);
        validateCapacity(matching, 1, schedule.getId(), now);
    }

    @Transactional
    public void expirePendingSchedules() {
        expireOutdatedSchedules(ptScheduleRepository.findAllPendingSchedulesWithFetch());
    }

    private java.util.Map<Long, String> getTraineeRealNameMapByTrainer(Long trainerId) {
        List<TrainerTraineeMatching> matchings = matchingRepository.findAllByTrainerId(trainerId);
        return matchings.stream()
                .filter(m -> m.getRealName() != null && !m.getRealName().isBlank())
                .collect(Collectors.toMap(
                        m -> m.getTrainee().getId(),
                        TrainerTraineeMatching::getRealName,
                        (existing, replacement) -> existing
                ));
    }

    private PtScheduleResponseDto convertToDto(PtSchedule schedule) {
        return convertToDto(schedule, null);
    }

    private PtScheduleResponseDto convertToDto(PtSchedule schedule, java.util.Map<Long, String> realNameMap) {
        String realName = realNameMap != null ? realNameMap.get(schedule.getTrainee().getId()) : null;
        return PtScheduleResponseDto.builder()
                .id(schedule.getId())
                .trainerId(schedule.getTrainer().getId())
                .trainerName(schedule.getTrainer().getName())
                .traineeId(schedule.getTrainee().getId())
                .traineeName(schedule.getTrainee().getName())
                .traineeRealName(realName)
                .traineeProfileImage(schedule.getTrainee().getProfileImage())
                .scheduleDate(schedule.getScheduleDate())
                .startTime(schedule.getStartTime())
                .endTime(schedule.getEndTime())
                .status(schedule.getStatus())
                .requestedBy(schedule.getRequestedBy())
                .rejectReason(schedule.getRejectReason())
                .reProposedDate(schedule.getReProposedDate())
                .reProposedStartTime(schedule.getReProposedStartTime())
                .reProposedEndTime(schedule.getReProposedEndTime())
                .build();
    }

    /**
     * 회원이 트레이너에게 PT 일정을 단일 또는 일괄 반복으로 신청합니다. (상태: REQUESTED)
     */
    @Transactional
    public PtScheduleResponseDto requestPtSchedule(Long traineeId, com.linkfit.linkfit_web.matching.dto.PtScheduleRequestDto request) {
        User trainee = userRepository.findById(traineeId)
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 회원입니다."));

        if (trainee.getUserType() != com.linkfit.linkfit_web.user.domain.UserType.TRAINEE) {
            throw new ForbiddenOperationException("회원 계정만 PT 일정을 신청할 수 있습니다.");
        }

        User trainer = userRepository.findById(request.getTrainerId())
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 트레이너입니다."));

        TrainerTraineeMatching matching = validateMatching(trainer, trainee);

        if (request.getIndividualSchedules() == null || request.getIndividualSchedules().isEmpty()) {
            throw new IllegalArgumentException("신청할 PT 일정 정보를 1개 이상 입력해 주세요.");
        }

        LocalDateTime now = LocalDateTime.now(ptScheduleClock);

        List<PtSchedule> schedulesToSave = new ArrayList<>();
        for (com.linkfit.linkfit_web.matching.dto.PtScheduleRequestDto.IndividualScheduleDto dto : request.getIndividualSchedules()) {
            if (dto == null) {
                throw new IllegalArgumentException("일정 항목은 필수입니다.");
            }
            validateTime(dto.getDate(), dto.getStartTime(), dto.getEndTime(), now);
            validateBatchOverlap(schedulesToSave, dto.getDate(), dto.getStartTime(), dto.getEndTime());

            // 🛡️ 2. 동시간대 중복/오버랩 일정 존재 여부 사전 검증
            boolean isOverlapped = ptScheduleRepository.existsOverlappingSchedule(
                    trainer.getId(),
                    trainee.getId(),
                    dto.getDate(),
                    dto.getStartTime(),
                    dto.getEndTime(), null, now.toLocalDate(), now.toLocalTime()
            );
            if (isOverlapped) {
                String formattedTime = dto.getStartTime().toString().substring(0, 5);
                throw new IllegalArgumentException(
                        dto.getDate() + " " + formattedTime + " 시간대에 이미 예약되거나 요청 대기 중인 일정이 존재합니다."
                );
            }

            schedulesToSave.add(PtSchedule.builder()
                    .trainer(trainer)
                    .trainee(trainee)
                    .scheduleDate(dto.getDate())
                    .startTime(dto.getStartTime())
                    .endTime(dto.getEndTime())
                    .status("REQUESTED")
                    .requestedBy("TRAINEE")
                    .build());
        }

        validateCapacity(matching, schedulesToSave.size(), null, now);

        List<PtSchedule> savedList = ptScheduleRepository.saveAll(schedulesToSave);

        // 🔔 트레이너에게 인앱 및 FCM 푸시 알림 발행
        String notificationMessage = savedList.size() == 1
                ? trainee.getName() + "님이 " + savedList.get(0).getScheduleDate() + " (" + savedList.get(0).getStartTime().toString().substring(0, 5) + ") PT 일정을 요청했습니다."
                : trainee.getName() + "님이 PT 일정 " + savedList.size() + "건을 요청했습니다.";

        eventPublisher.publishEvent(new PushNotificationEvent(
                trainer.getId(),
                com.linkfit.linkfit_web.notification.domain.NotificationType.MATCHING,
                "PT 일정 요청 도착 📅",
                notificationMessage,
                "/members/schedules?t=" + System.currentTimeMillis()
        ));

        return convertToDto(savedList.get(0));
    }

    /**
     * 특정 사용자의 대기 중인(REQUESTED, RE_PROPOSED) PT 일정 요청 목록을 조회합니다.
     */
    @Transactional
    public List<PtScheduleResponseDto> getPendingPtSchedules(Long userId) {
        // 🧹 24시간 지난 비활성(거절/만료/취소) 일정 DB 자동 정리
        cleanupOldInactiveSchedules();

        List<PtSchedule> pendingSchedules = ptScheduleRepository.findPendingSchedulesForUser(
                userId, List.of("REQUESTED", "RE_PROPOSED")
        );

        // ⏰ 조회 시점에 지난 일정 자동 만료 검사 및 알림 발송
        expireOutdatedSchedules(pendingSchedules);

        return pendingSchedules.stream()
                .filter(s -> "REQUESTED".equals(s.getStatus()) || "RE_PROPOSED".equals(s.getStatus()))
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    /**
     * 🧹 24시간이 지난 거절(REJECTED), 만료(EXPIRED), 취소(CANCELLED) 일정 데이터를 DB에서 자동 삭제(Cleanup)합니다.
     */
    @Transactional
    public void cleanupOldInactiveSchedules() {
        java.time.Instant cutoffTime = ptScheduleClock.instant().minus(24, java.time.temporal.ChronoUnit.HOURS);
        ptScheduleRepository.deleteOldInactiveSchedules(cutoffTime);
    }

    /**
     * ⏰ 유효 시간이 지난 대기(REQUESTED) 및 제안(RE_PROPOSED) PT 일정을 감지하여 자동 만료(EXPIRED) 처리하고 양측에 알림을 발송합니다.
     */
    @Transactional
    public void expireOutdatedSchedules(List<PtSchedule> pendingSchedules) {
        if (pendingSchedules == null || pendingSchedules.isEmpty()) return;

        LocalDateTime now = LocalDateTime.now(ptScheduleClock);

        List<PtSchedule> expiredSchedules = new ArrayList<>();

        for (PtSchedule schedule : pendingSchedules) {
            if (!"REQUESTED".equals(schedule.getStatus()) && !"RE_PROPOSED".equals(schedule.getStatus())) {
                continue;
            }
            LocalDate targetDate = schedule.getEffectiveDate();
            LocalTime targetStartTime = schedule.getEffectiveStartTime();
            boolean isExpired = targetDate != null && targetStartTime != null
                    && !LocalDateTime.of(targetDate, targetStartTime).isAfter(now);

            if (isExpired) {
                schedule.expire();
                expiredSchedules.add(schedule);

                String formattedDate = targetDate.toString();
                String formattedTime = targetStartTime.toString().substring(0, 5);

                // 🔔 1) 회원에게 만료 알림 발송
                eventPublisher.publishEvent(new PushNotificationEvent(
                        schedule.getTrainee().getId(),
                        com.linkfit.linkfit_web.notification.domain.NotificationType.MATCHING,
                        "PT 일정 요청/제안 만료 ⏰",
                        formattedDate + " (" + formattedTime + ") PT 일정 요청/제안이 응답 가능 시간을 지나 만료되었습니다.",
                        "/pt/schedule?t=" + System.currentTimeMillis()
                ));

                // 🔔 2) 트레이너에게 만료 알림 발송
                eventPublisher.publishEvent(new PushNotificationEvent(
                        schedule.getTrainer().getId(),
                        com.linkfit.linkfit_web.notification.domain.NotificationType.MATCHING,
                        "PT 일정 요청/제안 만료 ⏰",
                        schedule.getTrainee().getName() + " 회원님의 " + formattedDate + " (" + formattedTime + ") PT 일정 요청/제안이 만료 처리되었습니다.",
                        "/members/schedules?t=" + System.currentTimeMillis()
                ));
            }
        }

        if (!expiredSchedules.isEmpty()) {
            ptScheduleRepository.saveAll(expiredSchedules);
        }
    }

    /**
     * 트레이너가 회원의 PT 일정 요청을 승인합니다. (상태: SCHEDULED)
     */
    @Transactional
    public PtScheduleResponseDto approvePtSchedule(Long trainerId, Long scheduleId) {
        PtSchedule schedule = ptScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 PT 일정 요청입니다."));

        if (!schedule.getTrainer().getId().equals(trainerId)) {
            throw new ForbiddenOperationException("해당 PT 일정 요청을 승인할 권한이 없습니다.");
        }

        schedule.requireStatus("REQUESTED");
        validateConfirmation(schedule);
        schedule.approve();

        // 🔔 회원에게 승인 알림 발행
        eventPublisher.publishEvent(new PushNotificationEvent(
                schedule.getTrainee().getId(),
                com.linkfit.linkfit_web.notification.domain.NotificationType.MATCHING,
                "PT 일정 신청 승인 ⭕",
                schedule.getScheduleDate() + " " + schedule.getStartTime().toString().substring(0, 5) + " PT 일정이 확정되었습니다.",
                "/pt/schedule/" + schedule.getId() 
        ));

        return convertToDto(schedule);
    }

    /**
     * PT 일정 요청을 거절합니다. (상태: REJECTED)
     */
    @Transactional
    public PtScheduleResponseDto rejectPtSchedule(Long userId, Long scheduleId, com.linkfit.linkfit_web.matching.dto.PtScheduleRejectRequestDto request) {
        PtSchedule schedule = ptScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 PT 일정 요청입니다."));

        boolean isTrainer = schedule.getTrainer().getId().equals(userId);
        boolean isTrainee = schedule.getTrainee().getId().equals(userId);

        if (!isTrainer && !isTrainee) {
            throw new ForbiddenOperationException("해당 PT 일정 요청을 거절할 권한이 없습니다.");
        }

        schedule.requirePending();
        validateTime(schedule.getEffectiveDate(), schedule.getEffectiveStartTime(),
                schedule.getEffectiveEndTime(), LocalDateTime.now(ptScheduleClock));
        String reason = request != null ? request.getRejectReason() : null;
        if (reason != null && reason.length() > 500) {
            throw new IllegalArgumentException("거절 사유는 500자 이하여야 합니다.");
        }
        schedule.reject(reason);

        User notifyTarget = isTrainer ? schedule.getTrainee() : schedule.getTrainer();
        String actorName = isTrainer ? "트레이너" : schedule.getTrainee().getName() + " 회원";

        // 🔔 거절 상대방에게 알림 발행
        eventPublisher.publishEvent(new PushNotificationEvent(
                notifyTarget.getId(),
                com.linkfit.linkfit_web.notification.domain.NotificationType.MATCHING,
                "PT 일정 요청 거절 ❌",
                actorName + "님이 " + schedule.getScheduleDate() + " PT 일정 변경 요청을 거절하였습니다.\n다른 일정을 제안해 주세요.",
                isTrainer ? ("/pt/schedule?t=" + System.currentTimeMillis()) : ("/members/schedules?t=" + System.currentTimeMillis())
        ));

        return convertToDto(schedule);
    }

    /**
     * 트레이너가 회원의 PT 일정 요청에 대해 대안 일시로 제안합니다. (상태: RE_PROPOSED)
     */
    @Transactional
    public PtScheduleResponseDto reProposePtSchedule(Long trainerId, Long scheduleId, com.linkfit.linkfit_web.matching.dto.PtScheduleReProposeRequestDto request) {
        PtSchedule schedule = ptScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 PT 일정 요청입니다."));

        if (!schedule.getTrainer().getId().equals(trainerId)) {
            throw new ForbiddenOperationException("해당 PT 일정에 제안할 권한이 없습니다.");
        }

        if (!"REQUESTED".equals(schedule.getStatus())) {
            throw new IllegalArgumentException("대기 중인 요청에 대해서만 제안이 가능합니다.");
        }

        LocalDateTime now = LocalDateTime.now(ptScheduleClock);
        TrainerTraineeMatching matching = validateMatching(schedule.getTrainer(), schedule.getTrainee());
        validateTime(schedule.getEffectiveDate(), schedule.getEffectiveStartTime(), schedule.getEffectiveEndTime(), now);
        validateTime(request.getReProposedDate(), request.getReProposedStartTime(), request.getReProposedEndTime(), now);
        validateOverlap(schedule, request.getReProposedDate(), request.getReProposedStartTime(), request.getReProposedEndTime(), now);
        validateCapacity(matching, 1, schedule.getId(), now);
        schedule.rePropose(
                request.getReProposedDate(),
                request.getReProposedStartTime(),
                request.getReProposedEndTime()
        );

        // 🔔 회원에게 대안 일시 제안 알림 발행
        eventPublisher.publishEvent(new PushNotificationEvent(
                schedule.getTrainee().getId(),
                com.linkfit.linkfit_web.notification.domain.NotificationType.MATCHING,
                "PT 일정 변경 제안 🔄",
                "트레이너님이 " + request.getReProposedDate() + " " + request.getReProposedStartTime().toString().substring(0, 5) + "으로 일정을 변경 제안했습니다.",
                "/pt/schedule?t=" + System.currentTimeMillis()
        ));

        return convertToDto(schedule);
    }

    /**
     * 회원이 트레이너의 대안 일시 재제안을 수락합니다. (상태: SCHEDULED)
     */
    @Transactional
    public PtScheduleResponseDto acceptReProposal(Long traineeId, Long scheduleId) {
        PtSchedule schedule = ptScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 PT 일정 요청입니다."));

        if (!schedule.getTrainee().getId().equals(traineeId)) {
            throw new ForbiddenOperationException("해당 제안을 수락할 권한이 없습니다.");
        }

        if (!"RE_PROPOSED".equals(schedule.getStatus())) {
            throw new IllegalArgumentException("트레이너가 제안한 요청만 수락할 수 있습니다.");
        }

        validateConfirmation(schedule);
        schedule.acceptReProposal();

        // 🔔 트레이너에게 제안 수락 알림 발행
        eventPublisher.publishEvent(new PushNotificationEvent(
                schedule.getTrainer().getId(),
                com.linkfit.linkfit_web.notification.domain.NotificationType.MATCHING,
                "PT 일정 제안 수락 🎉",
                schedule.getTrainee().getName() + "님이 " + schedule.getScheduleDate() + " " + schedule.getStartTime().toString().substring(0, 5) + " 제안을 수락하였습니다.",
                "/pt/schedule/" + schedule.getId()
        ));

        return convertToDto(schedule);
    }

    /**
     * PT 일정 상세 정보 및 매칭된 당일 운동 기록을 조회합니다. (관련 당사자만 가능)
     */
    public PtScheduleDetailResponseDto getScheduleDetail(Long userId, Long scheduleId) {
        PtSchedule schedule = ptScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("존재하지 않는 PT 일정입니다."));

        // 인가 검사: 담당 트레이너나 매칭 회원 본인이 아닌 경우 상세 조회 차단
        if (!schedule.getTrainer().getId().equals(userId) && !schedule.getTrainee().getId().equals(userId)) {
            throw new ForbiddenOperationException("해당 PT 일정 상세 정보를 조회할 권한이 없습니다.");
        }

        // 해당 PT 일정 식별자로 매핑된 운동 세션 기록을 조회하고, 존재할 경우 상세 DTO로 변환합니다.
        com.linkfit.linkfit_web.plan.dto.WorkoutSessionResponse workoutSessionResponse = workoutSessionRepository
                .findByPtScheduleId(scheduleId)
                .map(session -> workoutSessionService.getSession(session.getId(), schedule.getTrainee().getId()))
                .orElse(null);

        String traineeRealName = matchingRepository
                .findFirstByTrainerIdAndTraineeIdOrderByCreatedAtDesc(schedule.getTrainer().getId(), schedule.getTrainee().getId())
                .map(TrainerTraineeMatching::getRealName)
                .orElse(null);

        return PtScheduleDetailResponseDto.builder()
                .id(schedule.getId())
                .trainerId(schedule.getTrainer().getId())
                .trainerName(schedule.getTrainer().getName())
                .traineeId(schedule.getTrainee().getId())
                .traineeName(schedule.getTrainee().getName())
                .traineeRealName(traineeRealName)
                .traineeProfileImage(schedule.getTrainee().getProfileImage())
                .scheduleDate(schedule.getScheduleDate())
                .startTime(schedule.getStartTime())
                .endTime(schedule.getEndTime())
                .status(schedule.getStatus())
                .workoutSession(workoutSessionResponse)
                .build();
    }
}

