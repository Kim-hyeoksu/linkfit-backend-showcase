package com.linkfit.linkfit_web.plan.domain;

import com.linkfit.linkfit_web.user.domain.User;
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
import java.time.Instant;
import java.time.LocalDate;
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
@Table(
    name = "workout_sessions",
    indexes = {
        @jakarta.persistence.Index(name = "idx_ws_user_id", columnList = "user_id"),
        @jakarta.persistence.Index(name = "idx_ws_plan_id", columnList = "plan_id"),
        @jakarta.persistence.Index(name = "idx_ws_user_date", columnList = "user_id, session_date")
    }
)
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class WorkoutSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private Plan plan;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // 해당 운동 세션이 진행된 PT 일정 (개인 운동인 경우 null 허용)
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "pt_schedule_id", nullable = true)
    private com.linkfit.linkfit_web.matching.domain.PtSchedule ptSchedule;

    @Column(nullable = false)
    private LocalDate sessionDate;

    @Column(nullable = false)
    private Instant startedAt;

    @Column
    private Instant endedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private SessionStatus status = SessionStatus.IN_PROGRESS;

    @Column
    private Long totalDurationSeconds;

    @Column(length = 2000)
    private String memo;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private Instant updatedAt;

    public void pause() {
        if (this.status == SessionStatus.IN_PROGRESS) {
            this.status = SessionStatus.PAUSED;
        }
    }

    public void resume() {
        if (this.status == SessionStatus.PAUSED) {
            this.status = SessionStatus.IN_PROGRESS;
        }
    }

    public void complete(Instant endedAt, Long totalDurationSeconds) {
        this.endedAt = endedAt;
        this.totalDurationSeconds = totalDurationSeconds;
        this.status = SessionStatus.COMPLETED;
    }

    public void abort(Instant endedAt, Long totalDurationSeconds) {
        this.endedAt = endedAt;
        this.totalDurationSeconds = totalDurationSeconds;
        this.status = SessionStatus.ABORTED;
    }

    public void setMemo(String memo) {
        this.memo = memo;
    }

    public void detachPtSchedule() {
        this.ptSchedule = null;
    }
}
