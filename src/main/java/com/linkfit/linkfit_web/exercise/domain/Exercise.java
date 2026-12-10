package com.linkfit.linkfit_web.exercise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.MapKeyColumn;
import java.util.Map;
import org.hibernate.annotations.BatchSize;
import com.linkfit.linkfit_web.user.domain.User;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Getter
@Entity
@Table(name = "exercises")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class Exercise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user; // null이면 공용, 값이 있으면 특정 유저의 커스텀 운동

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "name_en", length = 150)
    private String nameEn;

    @Column(nullable = false, length = 100)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private BodyPart bodyPart; // 대분류 (예: CHEST, LEGS, etc.)

    // LAZY로 변경: 운동 목록 조회 시 targetMuscles를 한꺼번에 로드하지 않음.
    // @BatchSize: 실제 필요할 때 IN 쿼리로 최대 30개씩 묶어서 가져와 N+1 방지.
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "exercise_target_muscles", joinColumns = @JoinColumn(name = "exercise_id"))
    @MapKeyColumn(name = "muscle_name")
    @Column(name = "ratio")
    @BatchSize(size = 30)
    private Map<String, Double> targetMuscles;

    @Column(length = 50)
    private String equipment;

    @Column(length = 2000)
    private String description;

    @Column(name = "image_path", length = 500)
    private String imagePath;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    public void updateNameEn(String nameEn) {
        this.nameEn = nameEn;
    }

    public void updateImagePath(String imagePath) {
        this.imagePath = imagePath;
    }

    public void updateDetails(String name, String category, BodyPart bodyPart, 
                              String equipment, String description) {
        if (name != null) {
            this.name = name;
        }
        if (category != null) {
            this.category = category;
        }
        if (bodyPart != null) {
            this.bodyPart = bodyPart;
        }
        if (equipment != null) {
            this.equipment = equipment;
        }
        if (description != null) {
            this.description = description;
        }
    }

    public boolean isPublic() {
        return this.user == null;
    }

    public boolean isDeleted() {
        return this.deletedAt != null;
    }

    public void softDelete() {
        this.deletedAt = Instant.now();
    }
}
