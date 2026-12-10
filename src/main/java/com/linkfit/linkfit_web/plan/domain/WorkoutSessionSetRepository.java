package com.linkfit.linkfit_web.plan.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkoutSessionSetRepository extends JpaRepository<WorkoutSessionSet, Long> {

    List<WorkoutSessionSet> findBySessionExerciseWorkoutSessionIdOrderBySessionExerciseIdAscSetOrderAsc(
            Long workoutSessionId);

    List<WorkoutSessionSet> findBySessionExerciseIdOrderBySetOrder(Long sessionExerciseId);

    List<WorkoutSessionSet> findBySessionExerciseWorkoutSessionIdIn(List<Long> workoutSessionIds);

    void deleteBySessionExerciseId(Long sessionExerciseId);

    void deleteBySessionExerciseWorkoutSessionId(Long workoutSessionId);

    @org.springframework.data.jpa.repository.Query(
        "SELECT KEY(m), SUM(s.actualWeight * s.actualReps * VALUE(m)), SUM(s.actualWeight * s.actualReps) " +
        "FROM WorkoutSessionSet s " +
        "JOIN s.sessionExercise se " +
        "JOIN se.exercise e " +
        "JOIN e.targetMuscles m " +
        "JOIN se.workoutSession ws " +
        "WHERE ws.user.id = :userId " +
        "AND s.status = :setStatus " +
        "AND (cast(:startDate as date) IS NULL OR ws.sessionDate >= :startDate) " +
        "AND (cast(:endDate as date) IS NULL OR ws.sessionDate <= :endDate) " +
        "AND s.actualWeight IS NOT NULL AND s.actualReps IS NOT NULL " +
        "GROUP BY KEY(m)"
    )
    List<Object[]> findVolumeByBodyPartAndDateRange(
        @org.springframework.data.repository.query.Param("userId") Long userId,
        @org.springframework.data.repository.query.Param("setStatus") SessionSetStatus setStatus,
        @org.springframework.data.repository.query.Param("startDate") java.time.LocalDate startDate,
        @org.springframework.data.repository.query.Param("endDate") java.time.LocalDate endDate
    );
    @org.springframework.data.jpa.repository.Query(
        "SELECT ws.sessionDate, SUM(s.actualWeight * s.actualReps) " +
        "FROM WorkoutSessionSet s " +
        "JOIN s.sessionExercise se " +
        "JOIN se.workoutSession ws " +
        "WHERE ws.user.id = :userId " +
        "AND s.status = :setStatus " +
        "AND ws.sessionDate >= :startDate " +
        "AND ws.sessionDate <= :endDate " +
        "AND s.actualWeight IS NOT NULL AND s.actualReps IS NOT NULL " +
        "GROUP BY ws.sessionDate"
    )
    List<Object[]> findDailyVolumeByDateRange(
        @org.springframework.data.repository.query.Param("userId") Long userId,
        @org.springframework.data.repository.query.Param("setStatus") SessionSetStatus setStatus,
        @org.springframework.data.repository.query.Param("startDate") java.time.LocalDate startDate,
        @org.springframework.data.repository.query.Param("endDate") java.time.LocalDate endDate
    );
    @org.springframework.data.jpa.repository.Query(
        "SELECT ws.id, ws.sessionDate, e.name, VALUE(m), SUM(s.actualWeight * s.actualReps * VALUE(m)), SUM(s.actualWeight * s.actualReps) " +
        "FROM WorkoutSessionSet s " +
        "JOIN s.sessionExercise se " +
        "JOIN se.exercise e " +
        "JOIN e.targetMuscles m " +
        "JOIN se.workoutSession ws " +
        "WHERE ws.user.id = :userId " +
        "AND s.status = :setStatus " +
        "AND KEY(m) = :muscleName " +
        "AND (cast(:startDate as date) IS NULL OR ws.sessionDate >= :startDate) " +
        "AND (cast(:endDate as date) IS NULL OR ws.sessionDate <= :endDate) " +
        "AND s.actualWeight IS NOT NULL AND s.actualReps IS NOT NULL " +
        "GROUP BY ws.id, ws.sessionDate, e.name, VALUE(m) " +
        "ORDER BY ws.sessionDate DESC, ws.id DESC"
    )
    List<Object[]> findSessionHistoryByMuscle(
        @org.springframework.data.repository.query.Param("userId") Long userId,
        @org.springframework.data.repository.query.Param("muscleName") String muscleName,
        @org.springframework.data.repository.query.Param("setStatus") SessionSetStatus setStatus,
        @org.springframework.data.repository.query.Param("startDate") java.time.LocalDate startDate,
        @org.springframework.data.repository.query.Param("endDate") java.time.LocalDate endDate
    );
}
