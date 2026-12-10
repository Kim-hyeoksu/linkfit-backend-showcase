package com.linkfit.linkfit_web.exercise.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExerciseRepository extends JpaRepository<Exercise, Long> {
    boolean existsByName(String name);

    Optional<Exercise> findByName(String name);

    // 시스템 운동(user_id IS NULL) 중 해당 이름이 존재하는지 확인
    boolean existsByNameAndUserIdIsNull(String name);

    // targetMuscles를 함께 로드하여 LazyInitializationException 방지 (삭제되지 않은 운동만)
    @Query("SELECT DISTINCT e FROM Exercise e LEFT JOIN FETCH e.targetMuscles WHERE (e.user IS NULL OR e.user.id = :userId) AND e.deletedAt IS NULL")
    List<Exercise> findByUserIsNullOrUserId(@Param("userId") Long userId);

    // 단건 조회 시에도 targetMuscles fetch
    @Query("SELECT e FROM Exercise e LEFT JOIN FETCH e.targetMuscles WHERE e.id = :id")
    Optional<Exercise> findByIdWithTargetMuscles(@Param("id") Long id);

    // 동일 사용자가 같은 이름의 운동을 가지고 있는지 확인 (삭제되지 않은 운동만)
    @Query("SELECT CASE WHEN COUNT(e) > 0 THEN true ELSE false END FROM Exercise e WHERE e.user.id = :userId AND e.name = :name AND e.deletedAt IS NULL")
    boolean existsByUserIdAndName(@Param("userId") Long userId, @Param("name") String name);

    // 2주 이전에 soft delete된 운동 조회 (자동 정리용)
    @Query("SELECT e FROM Exercise e WHERE e.deletedAt IS NOT NULL AND e.deletedAt < :threshold")
    List<Exercise> findDeletedBefore(@Param("threshold") Instant threshold);

    // 시스템 운동 개수 조회 (초기화 스킵 여부 판단용)
    long countByUserIsNull();
}
