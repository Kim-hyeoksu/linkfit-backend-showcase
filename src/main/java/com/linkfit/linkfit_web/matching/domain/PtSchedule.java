package com.linkfit.linkfit_web.matching.domain;

import com.linkfit.linkfit_web.user.domain.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Getter
@Entity
@Table(name = "pt_schedule")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class PtSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private long version;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer_id", nullable = false)
    private User trainer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainee_id", nullable = false)
    private User trainee;

    @Column(name = "schedule_date", nullable = false)
    private LocalDate scheduleDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Builder.Default
    @Column(nullable = false, length = 20)
    private String status = "SCHEDULED"; // REQUESTED, SCHEDULED, REJECTED, RE_PROPOSED, COMPLETED, CANCELLED

    @Column(name = "requested_by", length = 20)
    private String requestedBy; // TRAINEE, TRAINER

    @Column(name = "reject_reason", length = 500)
    private String rejectReason;

    @Column(name = "re_proposed_date")
    private LocalDate reProposedDate;

    @Column(name = "re_proposed_start_time")
    private LocalTime reProposedStartTime;

    @Column(name = "re_proposed_end_time")
    private LocalTime reProposedEndTime;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public void updateStatus(String status) {
        this.status = status;
    }

    /**
     * 일정 날짜, 시작/종료 시각을 수정합니다. (트레이너 전용)
     */
    public void update(java.time.LocalDate scheduleDate, java.time.LocalTime startTime, java.time.LocalTime endTime) {
        requireStatus("SCHEDULED");
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    /**
     * 요청을 승인하여 확정 일정(SCHEDULED)으로 변경합니다.
     */
    public void approve() {
        requireStatus("REQUESTED");
        this.status = "SCHEDULED";
    }

    /**
     * 요청을 거절합니다.
     */
    public void reject(String reason) {
        requirePending();
        this.status = "REJECTED";
        this.rejectReason = reason;
    }

    /**
     * 트레이너가 대안 일시로 재제안합니다.
     */
    public void rePropose(LocalDate reProposedDate, LocalTime reProposedStartTime, LocalTime reProposedEndTime) {
        requireStatus("REQUESTED");
        this.status = "RE_PROPOSED";
        this.reProposedDate = reProposedDate;
        this.reProposedStartTime = reProposedStartTime;
        this.reProposedEndTime = reProposedEndTime;
    }

    /**
     * 회원이 트레이너의 제안을 수락하여 확정 일정으로 업데이트합니다.
     */
    public void acceptReProposal() {
        requireStatus("RE_PROPOSED");
        if (reProposedDate == null || reProposedStartTime == null || reProposedEndTime == null) {
            throw new IllegalArgumentException("재제안 날짜와 시작·종료 시간이 필요합니다.");
        }
        this.scheduleDate = this.reProposedDate;
        this.startTime = this.reProposedStartTime;
        this.endTime = this.reProposedEndTime;
        this.status = "SCHEDULED";
    }

    /**
     * 요청 또는 제안의 유효 시간이 경과하여 만료 처리합니다.
     */
    public void expire() {
        requirePending();
        this.status = "EXPIRED";
    }

    public LocalDate getEffectiveDate() {
        return "RE_PROPOSED".equals(status) ? reProposedDate : scheduleDate;
    }

    public LocalTime getEffectiveStartTime() {
        return "RE_PROPOSED".equals(status) ? reProposedStartTime : startTime;
    }

    public LocalTime getEffectiveEndTime() {
        return "RE_PROPOSED".equals(status) ? reProposedEndTime : endTime;
    }

    public void requireStatus(String expected) {
        if (!expected.equals(status)) {
            throw new IllegalArgumentException("현재 일정 상태에서는 처리할 수 없습니다: " + status);
        }
    }

    public void requirePending() {
        if (!"REQUESTED".equals(status) && !"RE_PROPOSED".equals(status)) {
            throw new IllegalArgumentException("대기 중인 신청이나 재제안만 처리할 수 있습니다.");
        }
    }
}
