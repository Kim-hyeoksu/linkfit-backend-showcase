package com.linkfit.linkfit_web.plan.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkoutSessionRepository extends JpaRepository<WorkoutSession, Long> {

    // 특정 PT 일정 식별자로 매핑된 운동 세션을 조회합니다.
    java.util.Optional<WorkoutSession> findByPtScheduleId(Long ptScheduleId);

    Optional<WorkoutSession> findFirstByUserIdAndPlanIdAndStatusInOrderByStartedAtDesc(
            Long userId, Long planId, List<SessionStatus> statuses);

    List<WorkoutSession> findByUserIdAndSessionDateBetweenOrderBySessionDateDescStartedAtDesc(
            Long userId, LocalDate from, LocalDate to);

    List<WorkoutSession> findByUserIdAndSessionDateBetweenAndStatusOrderBySessionDateDescStartedAtDesc(
            Long userId, LocalDate from, LocalDate to, SessionStatus status);
    Optional<WorkoutSession> findFirstByPlanIdInOrderByCreatedAtDesc(List<Long> planIds);

    // 날짜 기간 내 status 및 PT여부(isPt)를 동적으로 필터링하여 운동 세션 요약 목록을 조회하는 쿼리입니다.
    @org.springframework.data.jpa.repository.Query(
        "SELECT ws FROM WorkoutSession ws " +
        "WHERE ws.user.id = :userId " +
        "AND ws.sessionDate BETWEEN :from AND :to " +
        "AND (:status IS NULL OR ws.status = :status) " +
        "AND (:isPt IS NULL OR " +
        "     (:isPt = true AND ws.ptSchedule IS NOT NULL) OR " +
        "     (:isPt = false AND ws.ptSchedule IS NULL)) " +
        "ORDER BY ws.sessionDate DESC, ws.startedAt DESC"
    )
    List<WorkoutSession> findSessionsWithFilter(
        @org.springframework.data.repository.query.Param("userId") Long userId,
        @org.springframework.data.repository.query.Param("from") LocalDate from,
        @org.springframework.data.repository.query.Param("to") LocalDate to,
        @org.springframework.data.repository.query.Param("status") SessionStatus status,
        @org.springframework.data.repository.query.Param("isPt") Boolean isPt
    );

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(w) FROM WorkoutSession w WHERE w.user.id = :userId AND w.status = :status AND w.sessionDate >= :startDate AND w.sessionDate <= :endDate")
    long countByUserIdAndStatusAndSessionDateBetween(
        @org.springframework.data.repository.query.Param("userId") Long userId, 
        @org.springframework.data.repository.query.Param("status") SessionStatus status, 
        @org.springframework.data.repository.query.Param("startDate") LocalDate startDate, 
        @org.springframework.data.repository.query.Param("endDate") LocalDate endDate);

    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT w.sessionDate FROM WorkoutSession w WHERE w.user.id = :userId AND w.status = :status ORDER BY w.sessionDate DESC")
    List<LocalDate> findDistinctSessionDatesByUserIdAndStatus(
        @org.springframework.data.repository.query.Param("userId") Long userId, 
        @org.springframework.data.repository.query.Param("status") SessionStatus status);

    Optional<WorkoutSession> findFirstByUserIdAndStatusInOrderByStartedAtDesc(Long userId, List<SessionStatus> statuses);

    Optional<WorkoutSession> findFirstByUserIdAndStatusAndPlanIsNotNullOrderByEndedAtDesc(Long userId, SessionStatus status);

    boolean existsByPlanId(Long planId);

    @org.springframework.data.jpa.repository.Query("SELECT w FROM WorkoutSession w WHERE w.user.id IN :userIds AND w.status = :status AND w.sessionDate >= :startDate ORDER BY w.sessionDate DESC")
    List<WorkoutSession> findAllByUserIdInAndStatusAndSessionDateAfter(
        @org.springframework.data.repository.query.Param("userIds") List<Long> userIds, 
        @org.springframework.data.repository.query.Param("status") SessionStatus status, 
        @org.springframework.data.repository.query.Param("startDate") LocalDate startDate);
}
