package com.linkfit.linkfit_web.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
@Table(name = "users")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    @Column(unique = true, length = 120)
    private String email;

    @Column(length = 100)
    private String name;

    @Column(length = 30, nullable = false)
    @Builder.Default
    private String phone = "";

    @Column(length = 10, nullable = false)
    @Builder.Default
    private String countryCode = "KR";

    @Column(nullable = false)
    @Builder.Default
    private boolean phoneVerified = false;

    private LocalDate birthDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Builder.Default
    private ExerciseLevel exerciseLevel = ExerciseLevel.LOW;

    @Column(length = 255)
    private String profileImage;

    @Column(length = 100)
    private String centerName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private UserType userType = UserType.TRAINEE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private UserStatus status = UserStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private SocialProvider socialProvider;

    @Column(length = 255)
    private String socialId;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private Instant modifiedAt;

    private Instant lastLoginAt;

    @Column(length = 64)
    private String lastLoginIp;

    @Column(nullable = false)
    @Builder.Default
    private Integer loginAttemptCount = 0;

    private Instant accountLockedUntil;

    @Column(nullable = true, columnDefinition = "boolean default true")
    @Builder.Default
    private boolean pushEnabled = true;

    @Column(nullable = true, columnDefinition = "boolean default true")
    @Builder.Default
    private boolean morningBriefingEnabled = true;

    @Column(nullable = true, columnDefinition = "boolean default true")
    @Builder.Default
    private boolean ptReminderEnabled = true;

    // 회원의 특이사항 (질환, 주의사항 등)
    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Embedded
    @Builder.Default
    private DietGoal dietGoal = DietGoal.empty();

    public User update(String name, String profileImage) {
        this.name = name;
        this.profileImage = profileImage;
        return this;
    }

    public void updateProfile(
            String name,
            LocalDate birthDate,
            Gender gender,
            ExerciseLevel exerciseLevel,
            String profileImage,
            Integer goalCalories,
            Integer goalCarbohydrate,
            Integer goalProtein,
            Integer goalFat,
            String notes) {
        if (name != null) this.name = name;
        if (birthDate != null) this.birthDate = birthDate;
        if (gender != null) this.gender = gender;
        if (exerciseLevel != null) this.exerciseLevel = exerciseLevel;
        if (profileImage != null) this.profileImage = profileImage;
        if (notes != null) this.notes = notes;
        
        // DietGoal이 null인 경우 기본값으로 초기화 (기존 DB 데이터 호환)
        DietGoal currentDietGoal = (this.dietGoal != null) ? this.dietGoal : DietGoal.empty();
        
        // DietGoal 업데이트 (Partial update 지원)
        this.dietGoal = DietGoal.builder()
                .calories(goalCalories != null ? goalCalories : currentDietGoal.getCalories())
                .carbohydrate(goalCarbohydrate != null ? goalCarbohydrate : currentDietGoal.getCarbohydrate())
                .protein(goalProtein != null ? goalProtein : currentDietGoal.getProtein())
                .fat(goalFat != null ? goalFat : currentDietGoal.getFat())
                .build();
    }

    /**
     * 사용자의 역할을 업데이트합니다.
     * 최초 회원가입 후 온보딩 단계 등에서 트레이너(TRAINER) 또는 트레이니(TRAINEE) 역할을 선택할 때 사용됩니다.
     * 
     * @param userType 변경할 사용자 역할 (TRAINER, TRAINEE 등)
     */
    public void updateUserType(UserType userType) {
        if (userType != null) {
            this.userType = userType;
        }
    }

    /**
     * 사용자의 소속 센터명을 업데이트합니다.
     * 트레이너 역할인 사용자의 프로필 관리 등에서 소속 센터 정보를 수정할 때 사용됩니다.
     * 
     * @param centerName 변경할 소속 센터명
     */
    public void updateCenterName(String centerName) {
        this.centerName = centerName;
    }

    public void updatePushEnabled(boolean pushEnabled) {
        this.pushEnabled = pushEnabled;
    }

    public void updateNotificationSettings(Boolean pushEnabled, Boolean morningBriefingEnabled, Boolean ptReminderEnabled) {
        if (pushEnabled != null) this.pushEnabled = pushEnabled;
        if (morningBriefingEnabled != null) this.morningBriefingEnabled = morningBriefingEnabled;
        if (ptReminderEnabled != null) this.ptReminderEnabled = ptReminderEnabled;
    }

    /**
     * 사용자의 특이사항(메모) 정보를 업데이트합니다.
     * 트레이너가 회원의 주의사항을 기록하거나 수정할 때 사용됩니다.
     * 
     * @param notes 업데이트할 특이사항 내용
     */
    public void updateNotes(String notes) {
        this.notes = notes;
    }

    public void softDelete() {
        this.deletedAt = LocalDateTime.now();
    }

    public void restore() {
        this.deletedAt = null;
    }

    public boolean isDeleted() {
        return this.deletedAt != null;
    }

    public String getRoleKey() {
        return this.userType.getKey();
    }
}
