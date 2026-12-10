package com.linkfit.linkfit_web.diet.presentation;

import com.linkfit.linkfit_web.diet.application.FoodService;
import com.linkfit.linkfit_web.diet.dto.FoodResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/foods")
@RequiredArgsConstructor
@Tag(name = "Foods", description = "음식 DB 검색 API")
public class FoodController {

    private final FoodService foodService;

    @Operation(
        summary = "음식 검색 (단어 포함)",
        description = "키워드로 음식을 검색합니다. 음식 이름 또는 제조사 이름에 키워드가 포함된 음식을 반환합니다. "
            + "(pg_trgm GIN 트라이그램 인덱스를 활용하여 '가슴' 검색 시 '닭가슴살', '오리가슴살' 등 단어 중간 포함 항목을 조회합니다.) "
            + "No-Offset 기반의 Slice를 반환합니다."
    )
    @GetMapping("/search")
    public ResponseEntity<Slice<FoodResponse>> searchFoods(
            @RequestParam String keyword,
            @RequestParam(required = false) Long lastFoodId,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(foodService.searchFoods(keyword, lastFoodId, pageable));
    }

    @Operation(
        summary = "유사 음식 검색 (오타/유사도)",
        description = "입력한 키워드와 유사한 음식들을 similarity(유사도 점수) 순으로 정렬하여 반환합니다. "
            + "(예: '닭가슴스' 검색 시 오타를 감지하여 '닭가슴살' 추천)"
    )
    @GetMapping("/similar")
    public ResponseEntity<java.util.List<FoodResponse>> getSimilarFoods(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "0.3") double threshold,
            @RequestParam(defaultValue = "20") int limit) {
        return ResponseEntity.ok(foodService.getSimilarFoods(keyword, threshold, limit));
    }
}
