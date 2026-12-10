package com.linkfit.linkfit_web.diet.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FoodRepository extends JpaRepository<Food, Long> {
    /**
     * pg_trgm GIN 인덱스를 활용한 단어 포함 검색 (ILIKE) + No-Offset 페이징
     */
    @Query(value = "SELECT * FROM foods f " +
                   "WHERE (f.food_name ILIKE CONCAT('%', :keyword, '%') OR f.maker_name ILIKE CONCAT('%', :keyword, '%')) " +
                   "AND (:lastFoodId IS NULL OR f.id < :lastFoodId) " +
                   "ORDER BY f.id DESC " +
                   "LIMIT :limit", nativeQuery = true)
    List<Food> findByKeywordNoOffset(
            @Param("keyword") String keyword,
            @Param("lastFoodId") Long lastFoodId,
            @Param("limit") int limit
    );

    /**
     * pg_trgm similarity 연산자(%) 및 함수를 활용한 유사 음식(오타/유사도) 검색
     */
    @Query(value = "SELECT * FROM foods f " +
                   "WHERE f.food_name % :keyword OR similarity(f.food_name, :keyword) > :threshold " +
                   "ORDER BY similarity(f.food_name, :keyword) DESC " +
                   "LIMIT :limit", nativeQuery = true)
    List<Food> findSimilarFoods(
            @Param("keyword") String keyword,
            @Param("threshold") double threshold,
            @Param("limit") int limit
    );
}
