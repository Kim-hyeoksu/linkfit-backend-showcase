package com.linkfit.linkfit_web.diet.dto;

import com.linkfit.linkfit_web.diet.domain.Food;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class FoodResponse {

    @Schema(description = "음식 ID")
    private final Long id;

    @Schema(description = "식품 코드")
    private final String foodCode;

    @Schema(description = "식품명")
    private final String foodName;

    @Schema(description = "제조사명")
    private final String makerName;

    @Schema(description = "카테고리")
    private final String category;

    @Schema(description = "총 중량 (g)")
    private final BigDecimal totalWeight;

    @Schema(description = "1회 제공량 (g)")
    private final BigDecimal servingSize;

    @Schema(description = "칼로리 (kcal)")
    private final BigDecimal calories;

    @Schema(description = "탄수화물 (g)")
    private final BigDecimal carbohydrate;

    @Schema(description = "단백질 (g)")
    private final BigDecimal protein;

    @Schema(description = "지방 (g)")
    private final BigDecimal fat;

    @Schema(description = "당류 (g)")
    private final BigDecimal sugars;

    @Schema(description = "나트륨 (mg)")
    private final BigDecimal sodium;

    @Schema(description = "트랜스지방 (g)")
    private final BigDecimal transFat;

    public static FoodResponse from(Food food) {
        return FoodResponse.builder()
                .id(food.getId())
                .foodCode(food.getFoodCode())
                .foodName(food.getFoodName())
                .makerName(food.getMakerName())
                .category(food.getCategory())
                .totalWeight(food.getTotalWeight())
                .servingSize(food.getServingSize())
                .calories(food.getCalories())
                .carbohydrate(food.getCarbohydrate())
                .protein(food.getProtein())
                .fat(food.getFat())
                .sugars(food.getSugars())
                .sodium(food.getSodium())
                .transFat(food.getTransFat())
                .build();
    }
}
