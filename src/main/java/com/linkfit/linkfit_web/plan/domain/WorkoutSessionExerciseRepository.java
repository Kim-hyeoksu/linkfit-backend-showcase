package com.linkfit.linkfit_web.plan.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkoutSessionExerciseRepository extends JpaRepository<WorkoutSessionExercise, Long> {

    List<WorkoutSessionExercise> findByWorkoutSessionIdOrderByOrderIndex(Long workoutSessionId);

    @org.springframework.data.jpa.repository.Query(
        "SELECT wse FROM WorkoutSessionExercise wse " +
        "JOIN FETCH wse.exercise e " +
        "LEFT JOIN FETCH e.targetMuscles " +
        "WHERE wse.workoutSession.id = :workoutSessionId " +
        "ORDER BY wse.orderIndex"
    )
    List<WorkoutSessionExercise> findByWorkoutSessionIdWithExerciseAndMuscles(
        @org.springframework.data.repository.query.Param("workoutSessionId") Long workoutSessionId
    );

    void deleteByWorkoutSessionId(Long workoutSessionId);

    @org.springframework.data.jpa.repository.Query(
        value = "SELECT wse FROM WorkoutSessionExercise wse " +
                "JOIN FETCH wse.workoutSession ws " +
                "JOIN FETCH ws.plan p " +
                "LEFT JOIN FETCH p.program prog " +
                "WHERE ws.user.id = :userId " +
                "AND wse.exercise.id = :exerciseId " +
                "AND (cast(:startDate as date) IS NULL OR ws.sessionDate >= :startDate) " +
                "AND (cast(:endDate as date) IS NULL OR ws.sessionDate <= :endDate)",
        countQuery = "SELECT COUNT(wse) FROM WorkoutSessionExercise wse " +
                     "JOIN wse.workoutSession ws " +
                     "WHERE ws.user.id = :userId " +
                     "AND wse.exercise.id = :exerciseId " +
                     "AND (cast(:startDate as date) IS NULL OR ws.sessionDate >= :startDate) " +
                     "AND (cast(:endDate as date) IS NULL OR ws.sessionDate <= :endDate)"
    )
    org.springframework.data.domain.Page<WorkoutSessionExercise> findHistoryWithOptionalDateRange(
        @org.springframework.data.repository.query.Param("userId") Long userId,
        @org.springframework.data.repository.query.Param("exerciseId") Long exerciseId,
        @org.springframework.data.repository.query.Param("startDate") java.time.LocalDate startDate,
        @org.springframework.data.repository.query.Param("endDate") java.time.LocalDate endDate,
        org.springframework.data.domain.Pageable pageable
    );
}
