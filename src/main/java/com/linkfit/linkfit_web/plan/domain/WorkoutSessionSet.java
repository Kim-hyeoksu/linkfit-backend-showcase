package com.linkfit.linkfit_web.plan.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Getter
@Entity
@Table(name = "workout_session_sets")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class WorkoutSessionSet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "session_exercise_id", nullable = false)
    private WorkoutSessionExercise sessionExercise;

    @Column(nullable = false)
    private Integer setOrder;

    @Column
    private Integer targetReps;

    @Column(precision = 8, scale = 2)
    private BigDecimal targetWeight;

    @Column
    private Integer targetRestSeconds;

    @Column
    private Integer actualReps;

    @Column(precision = 8, scale = 2)
    private BigDecimal actualWeight;

    @Column(precision = 4, scale = 2)
    private BigDecimal rpe;

    @Column
    private Integer restSeconds;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private SessionSetStatus status = SessionSetStatus.IN_PROGRESS;

    @Column
    private Instant completedAt;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private Instant updatedAt;

    public void applyUpdate(
            Integer actualReps,
            BigDecimal actualWeight,
            BigDecimal rpe,
            Integer restSeconds,
            SessionSetStatus status,
            Instant completedAt) {
        this.actualReps = actualReps != null ? actualReps : this.actualReps;
        this.actualWeight = actualWeight != null ? actualWeight : this.actualWeight;
        this.rpe = rpe != null ? rpe : this.rpe;
        this.restSeconds = restSeconds != null ? restSeconds : this.restSeconds;
        
        if (status != null) {
            // 상태가 COMPLETED로 변경되는데 기존에 완료 시각이 없었다면 현재 시간 기록
            if (status == SessionSetStatus.COMPLETED && this.status != SessionSetStatus.COMPLETED && completedAt == null) {
                this.completedAt = Instant.now();
            }
            this.status = status;
        }
        
        if (completedAt != null) {
            this.completedAt = completedAt;
        }
    }
}
