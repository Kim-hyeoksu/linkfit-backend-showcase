package com.linkfit.linkfit_web.diet.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "foods", indexes = {
        @Index(name = "idx_food_name", columnList = "food_name"),
        @Index(name = "idx_maker_name", columnList = "maker_name")
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Food {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "food_code", columnDefinition = "text")
    private String foodCode;

    @Column(name = "food_name", nullable = false, columnDefinition = "text")
    private String foodName;

    @Column(name = "maker_name", columnDefinition = "text")
    private String makerName;

    @Column(columnDefinition = "text")
    private String category;

    @Column(name = "total_weight", precision = 10, scale = 2)
    private BigDecimal totalWeight;

    @Column(name = "serving_size", precision = 10, scale = 2)
    private BigDecimal servingSize;

    @Column(precision = 10, scale = 2)
    private BigDecimal calories;

    @Column(precision = 10, scale = 2)
    private BigDecimal carbohydrate;

    @Column(precision = 10, scale = 2)
    private BigDecimal protein;

    @Column(precision = 10, scale = 2)
    private BigDecimal fat;

    @Column(precision = 10, scale = 2)
    private BigDecimal sugars;

    @Column(precision = 10, scale = 2)
    private BigDecimal sodium;

    @Column(name = "trans_fat", precision = 10, scale = 2)
    private BigDecimal transFat;

    @Column(name = "usage_count", nullable = false, columnDefinition = "bigint default 0")
    private Long usageCount = 0L;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    /**
     * 음식 사용 횟수를 증가시킵니다. (DietItem에 추가될 때마다 호출)
     */
    public void incrementUsageCount() {
        if (this.usageCount == null) {
            this.usageCount = 0L;
        }
        this.usageCount++;
    }
}
