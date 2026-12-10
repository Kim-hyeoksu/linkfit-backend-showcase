package com.linkfit.linkfit_web.plan.domain;

import com.linkfit.linkfit_web.program.domain.ExerciseProgram;
import com.linkfit.linkfit_web.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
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
@Table(
    name = "plans",
    indexes = {
        @jakarta.persistence.Index(name = "idx_plan_user_id", columnList = "user_id"),
        @jakarta.persistence.Index(name = "idx_plan_program_id", columnList = "program_id")
    }
)
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class Plan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = true)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(optional = true)
    @JoinColumn(name = "program_id")
    private ExerciseProgram program;

    @Column
    private Integer weekNumber;

    @Column
    private Integer day;

    @Column(nullable = false, length = 50)
    private String title;

    @Column(columnDefinition = "text", length = 200)
    private String description;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column
    private Instant lastCompletedAt;

    @Column
    private Instant deletedAt;

    public void update(String title, String description, Integer weekNumber, Integer day) {
        if (title != null && !title.isBlank()) {
            this.title = title;
        }
        if (description != null) {
            this.description = description;
        }
        if (weekNumber != null) {
            this.weekNumber = weekNumber;
        }
        if (day != null) {
            this.day = day;
        }
    }

    public void updateLastCompletedAt() {
        this.lastCompletedAt = Instant.now();
    }

    public void softDelete() {
        this.deletedAt = Instant.now();
    }

    public boolean isActive() {
        return this.deletedAt == null;
    }

    public boolean isDeleted() {
        return this.deletedAt != null;
    }
}
