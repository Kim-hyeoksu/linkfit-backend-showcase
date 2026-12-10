package com.linkfit.linkfit_web.plan.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanRepository extends JpaRepository<Plan, Long> {

    Page<Plan> findByProgramIsNullAndDeletedAtIsNull(Pageable pageable);

    Page<Plan> findByProgramIsNullAndUserIdAndDeletedAtIsNull(Long userId, Pageable pageable);

    Page<Plan> findByProgramIdAndDeletedAtIsNull(Long programId, Pageable pageable);

    List<Plan> findByProgramIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long programId);
    
    List<Plan> findByProgramIdAndDeletedAtIsNullOrderByWeekNumberAscDayAsc(Long programId);

    @Query("SELECT p FROM Plan p WHERE p.id = :id AND p.deletedAt IS NULL")
    Optional<Plan> findActiveById(@Param("id") Long id);

    // 삭제된 것 포함 전체 조회 (내부 관리용)
    List<Plan> findByProgramIdOrderByWeekNumberAscDayAsc(Long programId);

    long countByProgramId(Long programId);
}
