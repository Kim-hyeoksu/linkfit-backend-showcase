package com.linkfit.linkfit_web.matching.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface PtScheduleRepository extends JpaRepository<PtSchedule, Long> {

    List<PtSchedule> findAllByTrainerIdOrderByScheduleDateAscStartTimeAsc(Long trainerId);

    List<PtSchedule> findAllByTrainerIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Long trainerId, LocalDate startDate, LocalDate endDate);

    List<PtSchedule> findAllByTraineeIdOrderByScheduleDateAscStartTimeAsc(Long traineeId);

    // 트레이니의 오늘 포함 미래의 예약 중 가장 빠른 것 조회 (upcomingSchedule 표시용 - 단일 조회용)
    Optional<PtSchedule> findFirstByTraineeIdAndScheduleDateGreaterThanEqualAndStatusOrderByScheduleDateAscStartTimeAsc(
            Long traineeId, LocalDate date, String status);

    // 💡 N+1 문제 해결을 위해 JOIN FETCH를 도입한 오늘 특정 트레이너의 스케줄 조회 쿼리
    @Query("SELECT s FROM PtSchedule s " +
           "JOIN FETCH s.trainer " +
           "JOIN FETCH s.trainee " +
           "WHERE s.trainer.id = :trainerId " +
           "AND s.scheduleDate = :date " +
           "AND s.status = :status " +
           "ORDER BY s.startTime ASC")
    List<PtSchedule> findAllByTrainerIdAndScheduleDateAndStatusOrderByStartTimeAsc(
            @Param("trainerId") Long trainerId,
            @Param("date") LocalDate date,
            @Param("status") String status);

    // 💡 오늘의 트레이너 PT 일정 조회 (미완료 SCHEDULED 우선 정렬, 완료 COMPLETED는 후순위)
    @Query("SELECT s FROM PtSchedule s " +
           "JOIN FETCH s.trainer " +
           "JOIN FETCH s.trainee " +
           "WHERE s.trainer.id = :trainerId " +
           "AND s.scheduleDate = :date " +
           "ORDER BY CASE WHEN s.status = 'SCHEDULED' THEN 0 ELSE 1 END ASC, s.startTime ASC")
    List<PtSchedule> findTodayTrainerSchedulesWithCustomOrder(
            @Param("trainerId") Long trainerId,
            @Param("date") LocalDate date);

    long countByTrainerIdAndScheduleDateAndStatus(Long trainerId, LocalDate date, String status);

    @Query("SELECT s FROM PtSchedule s JOIN FETCH s.trainer JOIN FETCH s.trainee WHERE s.scheduleDate = :date AND s.status = :status")
    List<PtSchedule> findAllByScheduleDateAndStatusWithFetch(@Param("date") LocalDate date, @Param("status") String status);

    // 💡 N+1 문제를 방지하기 위해 JOIN FETCH를 적용한 필터링된 일정 목록 조회 쿼리
    @Query("SELECT s FROM PtSchedule s " +
           "JOIN FETCH s.trainer " +
           "JOIN FETCH s.trainee " +
           "WHERE s.trainer.id = :trainerId " +
           "AND (cast(:scheduleDate as date) IS NULL OR s.scheduleDate = :scheduleDate) " +
           "AND (cast(:startDate as date) IS NULL OR s.scheduleDate >= :startDate) " +
           "AND (cast(:endDate as date) IS NULL OR s.scheduleDate <= :endDate) " +
           "AND (cast(:traineeId as long) IS NULL OR s.trainee.id = :traineeId) " +
           "AND (cast(:searchQuery as string) IS NULL OR cast(:searchQuery as string) = '' OR s.trainee.name LIKE %:searchQuery% OR s.trainee.email LIKE %:searchQuery%) " +
           "ORDER BY s.scheduleDate ASC, s.startTime ASC")
    List<PtSchedule> findTrainerSchedulesFiltered(
            @Param("trainerId") Long trainerId,
            @Param("scheduleDate") LocalDate scheduleDate,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("traineeId") Long traineeId,
            @Param("searchQuery") String searchQuery
    );

    // 💡 N+1 문제를 방지하기 위해 JOIN FETCH를 적용한 회원의 필터링된 일정 목록 조회 쿼리
    @Query("SELECT s FROM PtSchedule s " +
           "JOIN FETCH s.trainer " +
           "JOIN FETCH s.trainee " +
           "WHERE s.trainee.id = :traineeId " +
           "AND (cast(:startDate as date) IS NULL OR s.scheduleDate >= :startDate) " +
           "AND (cast(:endDate as date) IS NULL OR s.scheduleDate <= :endDate) " +
           "ORDER BY s.scheduleDate ASC, s.startTime ASC")
    List<PtSchedule> findTraineeSchedulesFiltered(
            @Param("traineeId") Long traineeId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    // 💡 여러 트레이니의 오늘 이후의 가장 빠른 예약을 N+1 쿼리 없이 일괄 조회하기 위한 배치 쿼리
    @Query("SELECT s FROM PtSchedule s " +
           "JOIN FETCH s.trainer " +
           "JOIN FETCH s.trainee " +
           "WHERE s.trainee.id IN :traineeIds " +
           "AND s.scheduleDate >= :date " +
           "AND s.status = :status " +
           "ORDER BY s.scheduleDate ASC, s.startTime ASC")
    List<PtSchedule> findAllByTraineeIdInAndScheduleDateGreaterThanEqualAndStatusOrderByScheduleDateAscStartTimeAsc(
            @Param("traineeIds") List<Long> traineeIds,
            @Param("date") LocalDate date,
            @Param("status") String status
    );

    // 매칭별 예약 횟수
    @Query("""
            SELECT COUNT(s) FROM PtSchedule s
            WHERE s.trainer.id = :trainerId AND s.trainee.id = :traineeId
            AND (:excludedId IS NULL OR s.id <> :excludedId)
            AND (s.status = 'SCHEDULED' OR (
                s.status IN ('REQUESTED', 'RE_PROPOSED') AND (
                    (CASE WHEN s.status = 'RE_PROPOSED' THEN s.reProposedDate ELSE s.scheduleDate END) > :today
                    OR ((CASE WHEN s.status = 'RE_PROPOSED' THEN s.reProposedDate ELSE s.scheduleDate END) = :today
                        AND (CASE WHEN s.status = 'RE_PROPOSED' THEN s.reProposedStartTime ELSE s.startTime END) > :now)
                )
            ))
            """)
    long countReservedSchedules(@Param("trainerId") Long trainerId,
            @Param("traineeId") Long traineeId, @Param("excludedId") Long excludedId,
            @Param("today") LocalDate today, @Param("now") LocalTime now);

    // 💡 특정 사용자의 대기 중인(REQUESTED, RE_PROPOSED) 일정 요청 목록 JOIN FETCH 조회 (신청 수업 시각 빠른순 ASC 정렬)
    @Query("SELECT s FROM PtSchedule s " +
           "JOIN FETCH s.trainer " +
           "JOIN FETCH s.trainee " +
           "WHERE (s.trainer.id = :userId OR s.trainee.id = :userId) " +
           "AND s.status IN :statuses " +
           "ORDER BY COALESCE(s.reProposedDate, s.scheduleDate) ASC, COALESCE(s.reProposedStartTime, s.startTime) ASC")
    List<PtSchedule> findPendingSchedulesForUser(
            @Param("userId") Long userId,
            @Param("statuses") List<String> statuses
    );

    // 💡 전체 시스템 내 만료 검사를 위한 모든 대기/제안 일정 JOIN FETCH 조회
    @Query("SELECT s FROM PtSchedule s " +
           "JOIN FETCH s.trainer " +
           "JOIN FETCH s.trainee " +
           "WHERE s.status IN ('REQUESTED', 'RE_PROPOSED')")
    List<PtSchedule> findAllPendingSchedulesWithFetch();

    // 유효 시간 기준 일정 충돌
    @Query("""
            SELECT COUNT(s) > 0 FROM PtSchedule s
            WHERE (s.trainer.id = :trainerId OR s.trainee.id = :traineeId)
            AND (:excludedId IS NULL OR s.id <> :excludedId)
            AND s.status IN ('REQUESTED', 'RE_PROPOSED', 'SCHEDULED', 'COMPLETED')
            AND (CASE WHEN s.status = 'RE_PROPOSED' THEN s.reProposedDate ELSE s.scheduleDate END) = :date
            AND (CASE WHEN s.status = 'RE_PROPOSED' THEN s.reProposedStartTime ELSE s.startTime END) < :endTime
            AND (CASE WHEN s.status = 'RE_PROPOSED' THEN s.reProposedEndTime ELSE s.endTime END) > :startTime
            AND (s.status NOT IN ('REQUESTED', 'RE_PROPOSED') OR
                (CASE WHEN s.status = 'RE_PROPOSED' THEN s.reProposedDate ELSE s.scheduleDate END) > :today OR
                ((CASE WHEN s.status = 'RE_PROPOSED' THEN s.reProposedDate ELSE s.scheduleDate END) = :today AND
                 (CASE WHEN s.status = 'RE_PROPOSED' THEN s.reProposedStartTime ELSE s.startTime END) > :now))
            """)
    boolean existsOverlappingSchedule(
            @Param("trainerId") Long trainerId,
            @Param("traineeId") Long traineeId,
            @Param("date") LocalDate date,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludedId") Long excludedId,
            @Param("today") LocalDate today,
            @Param("now") LocalTime now
    );

    // 🧹 24시간이 지난 거절(REJECTED), 만료(EXPIRED), 취소(CANCELLED) 일정 DB 삭제 (Cleanup)
    @Modifying
    @Query("DELETE FROM PtSchedule s WHERE s.status IN ('REJECTED', 'EXPIRED', 'CANCELLED') AND s.updatedAt < :cutoffTime")
    void deleteOldInactiveSchedules(@Param("cutoffTime") java.time.Instant cutoffTime);
}
