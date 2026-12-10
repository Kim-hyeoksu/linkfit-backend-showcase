package com.linkfit.linkfit_web.diet.application;

import com.linkfit.linkfit_web.diet.domain.Food;
import com.linkfit.linkfit_web.diet.domain.FoodRepository;
import com.linkfit.linkfit_web.diet.dto.FoodResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FoodService {

    private final FoodRepository foodRepository;

    /**
     * 음식 이름 또는 제조사 이름으로 검색합니다.
     * 키워드가 포함된 음식을 반환합니다. (pg_trgm GIN 인덱스를 활용한 ILIKE 검색)
     */
    public Slice<FoodResponse> searchFoods(String keyword, Long lastFoodId, Pageable pageable) {
        int pageSize = pageable.getPageSize();
        // 다음 페이지 여부 확인을 위해 pageSize + 1개 조회
        List<Food> foods = foodRepository.findByKeywordNoOffset(keyword, lastFoodId, pageSize + 1);

        boolean hasNext = false;
        if (foods.size() > pageSize) {
            hasNext = true;
            foods.remove(pageSize);
        }

        Slice<Food> foodSlice = new SliceImpl<>(foods, pageable, hasNext);
        return foodSlice.map(FoodResponse::from);
    }

    /**
     * 입력된 키워드와 유사한 음식 목록을 추천 순으로 반환합니다. (pg_trgm similarity 활용)
     */
    public List<FoodResponse> getSimilarFoods(String keyword, double threshold, int limit) {
        return foodRepository.findSimilarFoods(keyword, threshold, limit).stream()
                .map(FoodResponse::from)
                .toList();
    }
}
