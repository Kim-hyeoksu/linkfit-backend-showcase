package com.linkfit.linkfit_web.plan;

import com.linkfit.linkfit_web.common.exception.GlobalExceptionHandler;
import com.linkfit.linkfit_web.plan.application.WorkoutSessionService;
import com.linkfit.linkfit_web.plan.dto.SyncSessionRequest;
import com.linkfit.linkfit_web.plan.dto.WorkoutSessionResponse;
import com.linkfit.linkfit_web.plan.presentation.WorkoutSessionController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkoutSessionControllerTest {

    private static final String SYNC_PATH = "/api/sessions/sync";
    private static final String REQUEST = """
            {
              "planId": 3,
              "ptScheduleId": 4,
              "startedAt": "2026-12-01T01:00:00Z",
              "endedAt": "2026-12-01T02:00:00Z",
              "exercises": [
                {
                  "tempId": "exercise-1", "exerciseId": 5, "orderIndex": 0,
                  "sets": [{"tempId": "set-1", "setOrder": 1, "reps": 10, "status": "COMPLETED"}]
                }
              ]
            }
            """;

    private WorkoutSessionService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(WorkoutSessionService.class);
        mvc = MockMvcBuilders.standaloneSetup(new WorkoutSessionController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        User principal = new User("2", "", List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 운동과_세트를_사용자_ID와_함께_한_번에_서비스로_전달한다() throws Exception {
        when(service.syncSession(any(), eq(2L))).thenReturn(WorkoutSessionResponse.builder().id(9L).build());

        mvc.perform(post(SYNC_PATH).contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(9));

        ArgumentCaptor<SyncSessionRequest> request = ArgumentCaptor.forClass(SyncSessionRequest.class);
        verify(service).syncSession(request.capture(), eq(2L));
        assertThat(request.getValue().getPtScheduleId()).isEqualTo(4L);
        assertThat(request.getValue().getExercises()).singleElement().satisfies(exercise -> {
            assertThat(exercise.getExerciseId()).isEqualTo(5L);
            assertThat(exercise.getSets()).singleElement().satisfies(set -> {
                assertThat(set.getSetOrder()).isEqualTo(1);
                assertThat(set.getReps()).isEqualTo(10);
            });
        });
    }

    @Test
    void 중첩_세트의_필수_값이_없으면_저장하지_않는다() throws Exception {
        String invalid = REQUEST.replace(", \"status\": \"COMPLETED\"", "");

        mvc.perform(post(SYNC_PATH).contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}
