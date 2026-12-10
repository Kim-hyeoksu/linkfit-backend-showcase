package com.linkfit.linkfit_web.matching.domain;

import com.linkfit.linkfit_web.user.domain.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Getter
@Entity
@Table(name = "trainer_trainee_matching")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class TrainerTraineeMatching {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer_id", nullable = false)
    private User trainer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainee_id", nullable = false)
    private User trainee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private MatchingStatus status = MatchingStatus.ACCEPTED;

    // 총 PT 세션 수
    private Integer totalSessions;

    // 잔여 PT 세션 수
    private Integer remainingSessions;

    // 트레이너가 관리하는 회원의 실제 본명
    @Column(length = 100)
    private String realName;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private Instant updatedAt;

    public void terminate() {
        this.status = MatchingStatus.TERMINATED;
    }

    public void reactivate() {
        this.status = MatchingStatus.ACCEPTED;
    }

    /**
     * 대기 상태(PENDING)인 매칭 신청을 최종 수락 처리합니다.
     */
    public void accept() {
        this.status = MatchingStatus.ACCEPTED;
    }

    /**
     * 종료된 매칭 관계를 대기 상태(PENDING)로 재활성화하여 신청 대기시킵니다.
     */
    public void requestReactivation() {
        this.status = MatchingStatus.PENDING;
    }

    /**
     * 매칭 정보(회원 본명, 총 횟수, 잔여 횟수)를 업데이트합니다.
     * 
     * @param realName 회원 본명
     * @param totalSessions 총 세션 수
     * @param remainingSessions 잔여 세션 수
     */
    public void updateMatchingInfo(String realName, Integer totalSessions, Integer remainingSessions) {
        if (realName != null) this.realName = realName;
        if (totalSessions != null) this.totalSessions = totalSessions;
        if (remainingSessions != null) this.remainingSessions = remainingSessions;
    }

    public boolean isAccepted() {
        return this.status == MatchingStatus.ACCEPTED;
    }
}
