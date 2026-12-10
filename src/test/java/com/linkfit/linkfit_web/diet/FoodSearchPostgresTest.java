package com.linkfit.linkfit_web.diet;

import com.linkfit.linkfit_web.diet.application.FoodService;
import com.linkfit.linkfit_web.diet.domain.Food;
import com.linkfit.linkfit_web.diet.domain.FoodRepository;
import com.linkfit.linkfit_web.diet.dto.FoodResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.driver-class-name=org.postgresql.Driver"
}, showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = FoodSearchPostgresTest.TestConfig.class)
@EnabledIfEnvironmentVariable(named = "PT_TEST_DB_URL", matches = "jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/linkfit_pt_test")
@DirtiesContext
class FoodSearchPostgresTest {

    @TestConfiguration
    @EntityScan(basePackageClasses = Food.class)
    @EnableJpaRepositories(basePackageClasses = FoodRepository.class)
    @Import(FoodService.class)
    static class TestConfig {
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("PT_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> "pt_test");
        registry.add("spring.datasource.password", () -> "");
    }

    @Autowired FoodService service;
    @Autowired JdbcTemplate jdbc;

    @Test
    void 이름과_제조사를_대소문자_구분_없이_검색하고_ID_역순으로_다음_페이지를_이어간다() {
        long oldest = insert("Whey PROTEIN 초코", null);
        long makerMatch = insert("요거트", "한국 proTein 식품");
        insert("오트밀", null);
        long nameMatch = insert("고단백 Protein 쿠키", "일반식품");
        long bothMatch = insert("Protein 바", "Protein 식품");

        Slice<FoodResponse> first = search(null, 2);
        assertThat(first.getContent()).extracting(FoodResponse::getId).containsExactly(bothMatch, nameMatch);
        assertThat(first.hasNext()).isTrue();

        Slice<FoodResponse> second = search(lastId(first), 2);
        assertThat(second.getContent()).extracting(FoodResponse::getId).containsExactly(makerMatch, oldest);
        assertThat(second.hasNext()).isFalse();
    }

    @Test
    void 첫_페이지_조회_후_삽입된_상위_ID는_이전_커서의_다음_페이지에_섞이지_않는다() {
        long oldest = insert("Protein 바", null);
        long middle = insert("Protein 쿠키", null);
        long newest = insert("Protein 우유", null);
        Slice<FoodResponse> first = search(null, 2);

        long insertedLater = insert("Protein 요거트", null);

        assertThat(first.getContent()).extracting(FoodResponse::getId).containsExactly(newest, middle);
        assertThat(search(lastId(first), 2).getContent()).extracting(FoodResponse::getId).containsExactly(oldest);
        assertThat(search(null, 2).getContent()).extracting(FoodResponse::getId).containsExactly(insertedLater, newest);
    }

    @Test
    void 결과가_페이지_크기와_같으면_다음_페이지가_없다() {
        long oldest = insert("Protein 바", null);
        long newest = insert("Protein 쿠키", null);

        Slice<FoodResponse> page = search(null, 2);
        assertThat(page.getContent()).extracting(FoodResponse::getId).containsExactly(newest, oldest);
        assertThat(page.hasNext()).isFalse();
        Slice<FoodResponse> afterLast = search(lastId(page), 2);
        assertThat(afterLast.getContent()).isEmpty();
        assertThat(afterLast.hasNext()).isFalse();
    }

    @Test
    void 검색_결과가_없으면_빈_목록을_반환한다() {
        insert("현미밥", null);

        Slice<FoodResponse> page = search(null, 2);
        assertThat(page.getContent()).isEmpty();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    @Sql("/db/migration/V21__add_pg_trgm_extension_and_gin_indexes.sql")
    void 부분_검색에_실패한_오타도_유사도_순으로_후보를_조회한다() {
        long closest = insert("Protein", null);
        long next = insert("Protein Shake", null);
        insert("Oatmeal", null);

        assertThat(service.searchFoods("proteinn", null, PageRequest.of(0, 2)).getContent()).isEmpty();
        assertThat(service.getSimilarFoods("proteinn", 0.3, 2)).extracting(FoodResponse::getId)
                .containsExactly(closest, next);
        assertThat(service.getSimilarFoods("proteinn", 0.3, 1)).extracting(FoodResponse::getId)
                .containsExactly(closest);
    }

    private Slice<FoodResponse> search(Long lastFoodId, int size) {
        return service.searchFoods("protein", lastFoodId, PageRequest.of(0, size));
    }

    private Long lastId(Slice<FoodResponse> slice) {
        return slice.getContent().get(slice.getNumberOfElements() - 1).getId();
    }

    private long insert(String name, String maker) {
        return jdbc.queryForObject(
                "INSERT INTO foods (food_name, maker_name) VALUES (?, ?) RETURNING id", Long.class, name, maker);
    }
}
