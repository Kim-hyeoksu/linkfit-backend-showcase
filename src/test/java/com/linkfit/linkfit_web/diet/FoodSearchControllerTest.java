package com.linkfit.linkfit_web.diet;

import com.linkfit.linkfit_web.diet.application.FoodService;
import com.linkfit.linkfit_web.diet.dto.FoodResponse;
import com.linkfit.linkfit_web.diet.presentation.FoodController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FoodSearchControllerTest {

    private FoodService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(FoodService.class);
        mvc = MockMvcBuilders.standaloneSetup(new FoodController(service))
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver()).build();
    }

    @Test
    void 첫_요청은_커서_없이_기본_크기_20개를_요청한다() throws Exception {
        PageRequest page = PageRequest.of(0, 20);
        when(service.searchFoods("닭가슴살", null, page)).thenReturn(new SliceImpl<>(
                List.of(FoodResponse.builder().id(42L).build()), page, true));

        mvc.perform(get("/api/foods/search").param("keyword", "닭가슴살"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(42))
                .andExpect(jsonPath("$.last").value(false));

        verify(service).searchFoods("닭가슴살", null, page);
    }

    @Test
    void 다음_요청은_마지막_음식_ID와_요청한_크기를_전달한다() throws Exception {
        PageRequest page = PageRequest.of(0, 2);
        when(service.searchFoods("닭가슴살", 42L, page)).thenReturn(new SliceImpl<>(
                List.of(FoodResponse.builder().id(41L).build()), page, false));

        mvc.perform(get("/api/foods/search").param("keyword", "닭가슴살").param("lastFoodId", "42").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(41))
                .andExpect(jsonPath("$.last").value(true));

        verify(service).searchFoods("닭가슴살", 42L, page);
    }

    @Test
    void 유사_검색은_기본_유사도와_최대_건수로_후보를_조회한다() throws Exception {
        when(service.getSimilarFoods("proteinn", 0.3, 20)).thenReturn(
                List.of(FoodResponse.builder().id(42L).foodName("Protein").build()));

        mvc.perform(get("/api/foods/similar").param("keyword", "proteinn"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(42))
                .andExpect(jsonPath("$[0].foodName").value("Protein"));

        verify(service).getSimilarFoods("proteinn", 0.3, 20);
    }
}
