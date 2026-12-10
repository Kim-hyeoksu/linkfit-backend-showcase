package com.linkfit.linkfit_web.plan.application;

import com.linkfit.linkfit_web.common.exception.ForbiddenOperationException;
import com.linkfit.linkfit_web.common.exception.ResourceNotFoundException;
import com.linkfit.linkfit_web.exercise.domain.Exercise;
import com.linkfit.linkfit_web.exercise.domain.ExerciseRepository;
import com.linkfit.linkfit_web.plan.domain.Plan;
import com.linkfit.linkfit_web.plan.domain.PlanRepository;
import com.linkfit.linkfit_web.plan.domain.SessionSetStatus;
import com.linkfit.linkfit_web.plan.domain.SessionStatus;
import com.linkfit.linkfit_web.plan.domain.WorkoutSession;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionExercise;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionExerciseRepository;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionRepository;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionSet;
import com.linkfit.linkfit_web.plan.domain.WorkoutSessionSetRepository;
import com.linkfit.linkfit_web.plan.dto.SessionExerciseResponse;
import com.linkfit.linkfit_web.plan.dto.SessionSetResponse;
import com.linkfit.linkfit_web.plan.dto.SyncSessionRequest;
import com.linkfit.linkfit_web.plan.dto.SyncSessionExerciseDto;
import com.linkfit.linkfit_web.plan.dto.SyncSessionSetDto;
import com.linkfit.linkfit_web.plan.dto.WorkoutSessionResponse;
import com.linkfit.linkfit_web.plan.dto.WorkoutSessionSummaryResponse;
import com.linkfit.linkfit_web.user.domain.User;
import com.linkfit.linkfit_web.user.domain.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WorkoutSessionService {

    private final WorkoutSessionRepository workoutSessionRepository;
    private final WorkoutSessionExerciseRepository workoutSessionExerciseRepository;
    private final WorkoutSessionSetRepository workoutSessionSetRepository;
    private final PlanRepository planRepository;
    private final ExerciseRepository exerciseRepository;
    private final UserRepository userRepository;
    
    // PT 일정 연동을 위해 PtScheduleRepository 의존성을 주입합니다.
    private final com.linkfit.linkfit_web.matching.domain.PtScheduleRepository ptScheduleRepository;
    private final com.linkfit.linkfit_web.matching.domain.TrainerTraineeMatchingRepository matchingRepository; // 매칭 정보 검증을 위해 추가
    private final org.springframework.context.ApplicationEventPublisher eventPublisher; // FCM 알림 발행을 위해 추가

    @Transactional(readOnly = true)
    public WorkoutSessionResponse getSession(Long sessionId, Long userId) {
        WorkoutSession session = getSessionOrThrow(sessionId);
        validateSessionOwnership(session, userId);

        List<WorkoutSessionExercise> sessionExercises =
                workoutSessionExerciseRepository.findByWorkoutSessionIdWithExerciseAndMuscles(sessionId);
        List<WorkoutSessionSet> sessionSets =
                workoutSessionSetRepository
                        .findBySessionExerciseWorkoutSessionIdOrderBySessionExerciseIdAscSetOrderAsc(
                                sessionId);
        return toResponse(session, sessionExercises, sessionSets);
    }

    @Transactional(readOnly = true)
    public List<WorkoutSessionSummaryResponse> getSessions(
            Long userId, LocalDate from, LocalDate to, SessionStatus status, Boolean isPt) {
        if (userId == null) {
            throw new IllegalArgumentException("userId는 필수입니다.");
        }
        if (from == null || to == null) {
            throw new IllegalArgumentException("from과 to는 필수입니다.");
        }
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("from은 to보다 이후일 수 없습니다.");
        }

        // isPt 및 status 필터링이 반영된 공용 JPQL 쿼리를 호출합니다.
        List<WorkoutSession> sessions =
                workoutSessionRepository.findSessionsWithFilter(userId, from, to, status, isPt);

        Map<Long, Double> volumeBySessionId = computeTotalVolumeBySessionIds(sessions);

        return sessions.stream()
                .map(
                        s ->
                                WorkoutSessionSummaryResponse.builder()
                                        .id(s.getId())
                                        .planId(s.getPlan().getId())
                                        .planTitle(s.getPlan().getTitle())
                                        .programId(
                                                s.getPlan().getProgram() != null
                                                        ? s.getPlan().getProgram().getId()
                                                        : null)
                                        .programName(
                                                s.getPlan().getProgram() != null
                                                        ? s.getPlan().getProgram().getProgramName()
                                                        : null)
                                        .userId(s.getUser().getId())
                                        .status(s.getStatus())
                                        .sessionDate(s.getSessionDate())
                                        .startedAt(s.getStartedAt())
                                        .endedAt(s.getEndedAt())
                                        .totalDurationSeconds(s.getTotalDurationSeconds())
                                        .totalVolume(volumeBySessionId.getOrDefault(s.getId(), 0.0))
                                        .memo(s.getMemo())
                                        .ptScheduleId(s.getPtSchedule() != null ? s.getPtSchedule().getId() : null) // PT일정 매핑 ID 매핑 추가
                                        .build())
                .toList();
    }

    private Map<Long, Double> computeTotalVolumeBySessionIds(List<WorkoutSession> sessions) {
        if (sessions.isEmpty()) {
            return Map.of();
        }
        List<Long> sessionIds = sessions.stream().map(WorkoutSession::getId).toList();
        Map<Long, Double> result = new HashMap<>();
        for (WorkoutSessionSet set : workoutSessionSetRepository.findBySessionExerciseWorkoutSessionIdIn(sessionIds)) {
            // COMPLETED 상태인 세트만 볼륨 계산
            if (set.getStatus() != SessionSetStatus.COMPLETED) {
                continue;
            }
            Integer reps = set.getActualReps();
            BigDecimal weight = set.getActualWeight();
            if (reps == null || weight == null) {
                continue;
            }
            Long sessionId = set.getSessionExercise().getWorkoutSession().getId();
            double volume = weight.multiply(BigDecimal.valueOf(reps)).doubleValue();
            result.merge(sessionId, volume, Double::sum);
        }
        return result;
    }

    @Transactional
    public void deleteSession(Long sessionId, Long userId) {
        WorkoutSession session = getSessionOrThrow(sessionId);
        validateSessionOwnership(session, userId);

        workoutSessionSetRepository.deleteBySessionExerciseWorkoutSessionId(sessionId);
        workoutSessionExerciseRepository.deleteByWorkoutSessionId(sessionId);
        workoutSessionRepository.delete(session);
    }

    @Transactional
    public WorkoutSessionResponse syncSession(SyncSessionRequest request, Long userId) {
        // 1. 사용자 조회
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        
        // 2. 플랜 조회
        Plan plan = planRepository.findById(request.getPlanId())
            .orElseThrow(() -> new ResourceNotFoundException("Plan not found"));
        
        // 3. PT 일정 조회 (요청 데이터에 ptScheduleId가 실려온 경우 매핑 및 비즈니스 연동 진행)
        com.linkfit.linkfit_web.matching.domain.PtSchedule ptSchedule = null;
        boolean shouldSendPtPush = false; // PT완료 푸시 발송 여부 플래그
        if (request.getPtScheduleId() != null) {
            ptSchedule = ptScheduleRepository.findById(request.getPtScheduleId())
                .orElseThrow(() -> new ResourceNotFoundException("PT 일정을 찾을 수 없습니다. ID: " + request.getPtScheduleId()));
            
            // 🔄 중복 차감 방지: 일정의 상태가 SCHEDULED(예약됨)인 경우에만 비즈니스 연동을 처리합니다.
            if ("SCHEDULED".equals(ptSchedule.getStatus())) {
                ptSchedule.updateStatus("COMPLETED"); // 일정을 완료 상태로 전환
                shouldSendPtPush = true; // 최초 완료 시 알림 대상 플래그 활성화
                
                // 트레이너와 회원의 유효한 매칭 관계를 찾아 잔여 횟수(remainingSessions)를 1 차감합니다.
                com.linkfit.linkfit_web.matching.domain.TrainerTraineeMatching matching = matchingRepository
                    .findByTrainerIdAndTraineeIdAndStatus(ptSchedule.getTrainer().getId(), userId, com.linkfit.linkfit_web.matching.domain.MatchingStatus.ACCEPTED)
                    .orElse(null);
                
                if (matching != null && matching.getRemainingSessions() != null && matching.getRemainingSessions() > 0) {
                    matching.updateMatchingInfo(
                        null,
                        null,
                        matching.getRemainingSessions() - 1
                    );
                }
            }
        }
        
        // 4. WorkoutSession 생성 (PT 일정 바인딩 포함)
        Long durationSeconds = java.time.Duration.between(
            request.getStartedAt(), 
            request.getEndedAt()
        ).getSeconds();
        
        WorkoutSession session = WorkoutSession.builder()
            .user(user)
            .plan(plan)
            .ptSchedule(ptSchedule) // 매핑된 PT 일정 적용
            .sessionDate(request.getStartedAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate())
            .startedAt(request.getStartedAt())
            .endedAt(request.getEndedAt())
            .totalDurationSeconds(durationSeconds)
            .status(SessionStatus.COMPLETED)
            .memo(request.getMemo())
            .build();
        
        session = workoutSessionRepository.save(session);

        // ⚡ [옵션 A] PT 세션 완료 FCM 푸시 알림 비동기 발행 (스케줄 상태 갱신 시점과 관계없이 연동 시 항상 발송되도록 완화)
        if (ptSchedule != null) {
            String title = String.format("⚡ %s님, 오늘 PT 수업 완료! 수고하셨습니다!", user.getName());
            String body = String.format("%s 트레이너와 함께한 오늘 수업 기록이 도착했어요. 오늘 하루도 오운완 완료! 👏", ptSchedule.getTrainer().getName());
            String deepLink = String.format("/workout/sessions/%d/complete", session.getId());

            eventPublisher.publishEvent(new com.linkfit.linkfit_web.notification.dto.PushNotificationEvent(
                userId, // 수신 대상 회원(Trainee) ID
                com.linkfit.linkfit_web.notification.domain.NotificationType.WORKOUT,
                title,
                body,
                deepLink
            ));
        }
        
        // 4. Exercises & Sets 생성
        if (request.getExercises() != null && !request.getExercises().isEmpty()) {
            for (SyncSessionExerciseDto exerciseDto : request.getExercises()) {
                Exercise exercise = exerciseRepository.findById(exerciseDto.getExerciseId())
                    .orElseThrow(() -> new ResourceNotFoundException("Exercise not found: " + exerciseDto.getExerciseId()));
                
                WorkoutSessionExercise sessionExercise = WorkoutSessionExercise.builder()
                    .workoutSession(session)
                    .exercise(exercise)
                    .orderIndex(exerciseDto.getOrderIndex())
                    .targetSets(exerciseDto.getSets() != null ? exerciseDto.getSets().size() : 0)
                    .targetReps(exerciseDto.getSets() != null && !exerciseDto.getSets().isEmpty() 
                        ? exerciseDto.getSets().get(0).getTargetReps() : null)
                    .targetWeight(exerciseDto.getSets() != null && !exerciseDto.getSets().isEmpty() 
                        ? exerciseDto.getSets().get(0).getTargetWeight() : null)
                    .targetRestSeconds(exerciseDto.getSets() != null && !exerciseDto.getSets().isEmpty() 
                        ? exerciseDto.getSets().get(0).getTargetRestSeconds() : null)
                    .build();
                
                sessionExercise = workoutSessionExerciseRepository.save(sessionExercise);
                
                // Sets 생성
                if (exerciseDto.getSets() != null) {
                    BigDecimal max1Rm = null;
                    
                    for (SyncSessionSetDto setDto : exerciseDto.getSets()) {
                        SessionSetStatus setStatus = switch (setDto.getStatus()) {
                            case "COMPLETED" -> SessionSetStatus.COMPLETED;
                            case "IN_PROGRESS" -> SessionSetStatus.IN_PROGRESS;
                            default -> SessionSetStatus.SKIPPED;
                        };
                        
                        WorkoutSessionSet set = WorkoutSessionSet.builder()
                            .sessionExercise(sessionExercise)
                            .setOrder(setDto.getSetOrder())
                            .targetReps(setDto.getTargetReps())
                            .targetWeight(setDto.getTargetWeight())
                            .targetRestSeconds(setDto.getTargetRestSeconds())
                            .actualReps(setDto.getReps())
                            .actualWeight(setDto.getWeight())
                            .rpe(setDto.getRpe())
                            .restSeconds(setDto.getRestSeconds())
                            .status(setStatus)
                            .completedAt(setDto.getCompletedAt())
                            .build();
                        
                        workoutSessionSetRepository.save(set);
                        
                        // 1RM 계산 (완료된 세트만)
                        if ("COMPLETED".equals(setDto.getStatus()) && setDto.getReps() != null && setDto.getWeight() != null) {
                            BigDecimal calculated1Rm = calculate1RM(setDto.getWeight(), setDto.getReps());
                            if (max1Rm == null || calculated1Rm.compareTo(max1Rm) > 0) {
                                max1Rm = calculated1Rm;
                            }
                        }
                    }
                    
                    // 운동의 최대 1RM 업데이트
                    if (max1Rm != null) {
                        sessionExercise.updateCalculated1Rm(max1Rm);
                    }
                }
            }
        }
        
        // 5. Plan의 lastCompletedAt 업데이트
        plan.updateLastCompletedAt();
        
        // 6. 응답 반환
        return getSession(session.getId(), userId);
    }

    private BigDecimal calculate1RM(BigDecimal weight, Integer reps) {
        if (weight == null || reps == null || reps == 0) {
            return weight;
        }
        // Brzycki 공식: 1RM = weight × (36 / (37 - reps))
        if (reps == 1) {
            return weight;
        }
        return weight.multiply(
            BigDecimal.valueOf(36.0 / (37.0 - reps))
        ).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private WorkoutSession getSessionOrThrow(Long sessionId) {
        return workoutSessionRepository
                .findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found."));
    }

    private void validateSessionOwnership(WorkoutSession session, Long userId) {
        if (!session.getUser().getId().equals(userId)) {
            // 회원 본인이 아니라면 매칭된 트레이너(ACCEPTED)인지 확인하여 조회를 승인합니다.
            boolean isMatchingTrainer = matchingRepository.existsByTrainerIdAndTraineeIdAndStatus(
                    userId, session.getUser().getId(), com.linkfit.linkfit_web.matching.domain.MatchingStatus.ACCEPTED
            );
            if (!isMatchingTrainer) {
                throw new ForbiddenOperationException("Only the session owner or matched trainer can perform this operation.");
            }
        }
    }

    private WorkoutSessionResponse toResponse(
            WorkoutSession session,
            List<WorkoutSessionExercise> exercises,
            List<WorkoutSessionSet> sets) {
        double totalVolume =
                sets.stream()
                        .filter(s -> s.getStatus() == SessionSetStatus.COMPLETED)
                        .mapToDouble(
                                s -> {
                                    Integer reps = s.getActualReps();
                                    BigDecimal weight = s.getActualWeight();
                                    if (reps == null || weight == null) {
                                        return 0.0;
                                    }
                                    return weight.multiply(BigDecimal.valueOf(reps)).doubleValue();
                                })
                        .sum();

        Map<Long, List<WorkoutSessionSet>> setMap =
                sets.stream()
                        .filter(s -> s.getStatus() == SessionSetStatus.COMPLETED)
                        .collect(Collectors.groupingBy(se -> se.getSessionExercise().getId()));

        List<SessionExerciseResponse> exerciseResponses =
                exercises.stream()
                        .sorted(Comparator.comparing(WorkoutSessionExercise::getOrderIndex))
                        .map(
                                se -> {
                                    List<WorkoutSessionSet> seSets = setMap.getOrDefault(se.getId(), List.of());
                                    List<SessionSetResponse> setResponses =
                                            seSets.stream()
                                                    .map(this::toSetResponse)
                                                    .toList();
                                    
                                    // 완료된 세트들의 볼륨 계산
                                    double completedVolume = seSets.stream()
                                            .mapToDouble(set -> {
                                                double weight = set.getActualWeight() != null 
                                                        ? set.getActualWeight().doubleValue() 
                                                        : 0.0;
                                                int reps = set.getActualReps() != null 
                                                        ? set.getActualReps() 
                                                        : 0;
                                                return weight * reps;
                                            })
                                            .sum();
                                    
                                    return SessionExerciseResponse.builder()
                                            .sessionExerciseId(se.getId())
                                            .exerciseId(se.getExercise().getId())
                                            .exerciseName(se.getExercise().getName())
                                            .bodyPart(se.getExercise().getBodyPart().name())
                                            .exerciseImagePath(se.getExercise().getImagePath())
                                            .equipment(se.getExercise().getEquipment())
                                            .targetMuscles(se.getExercise().getTargetMuscles())
                                            .orderIndex(se.getOrderIndex())
                                            .targetSets(se.getTargetSets())
                                            .targetReps(se.getTargetReps())
                                            .targetWeight(se.getTargetWeight())
                                            .targetRestSeconds(se.getTargetRestSeconds())
                                            .completedVolume(completedVolume)
                                            .sets(setResponses)
                                            .build();
                                })
                        .toList();

        return WorkoutSessionResponse.builder()
                .id(session.getId())
                .planId(session.getPlan().getId())
                .programId(
                        session.getPlan().getProgram() != null ? session.getPlan().getProgram().getId() : null)
                .programName(
                        session.getPlan().getProgram() != null
                                ? session.getPlan().getProgram().getProgramName()
                                : null)
                .userId(session.getUser().getId())
                .status(session.getStatus())
                .sessionDate(session.getSessionDate())
                .startedAt(session.getStartedAt())
                .endedAt(session.getEndedAt())
                .totalDurationSeconds(session.getTotalDurationSeconds())
                .totalVolume(totalVolume)
                .memo(session.getMemo())
                .exercises(exerciseResponses)
                .build();
    }

    private SessionSetResponse toSetResponse(WorkoutSessionSet set) {
        return SessionSetResponse.builder()
                .id(set.getId())
                .sessionExerciseId(set.getSessionExercise().getId())
                .setOrder(set.getSetOrder())
                .targetReps(set.getTargetReps())
                .targetWeight(set.getTargetWeight())
                .targetRestSeconds(set.getTargetRestSeconds())
                .reps(set.getActualReps())
                .weight(set.getActualWeight())
                .rpe(set.getRpe())
                .restSeconds(set.getRestSeconds())
                .status(set.getStatus())
                .completedAt(set.getCompletedAt())
                .build();
    }

    /**
     * 특정 회원의 특정 날짜 상세 운동 세션 목록을 조회하여 상세 응답 DTO로 반환합니다.
     */
    @Transactional(readOnly = true)
    public List<WorkoutSessionResponse> getDetailedSessionsByDate(Long userId, LocalDate date) {
        List<WorkoutSession> sessions = workoutSessionRepository
                .findByUserIdAndSessionDateBetweenOrderBySessionDateDescStartedAtDesc(userId, date, date);
        
        return sessions.stream()
                .map(s -> getSession(s.getId(), userId))
                .collect(Collectors.toList());
    }
}
