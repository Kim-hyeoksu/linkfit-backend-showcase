package com.linkfit.linkfit_web.matching;

import com.linkfit.linkfit_web.common.exception.*;
import com.linkfit.linkfit_web.matching.application.PtScheduleService;
import com.linkfit.linkfit_web.matching.presentation.PtScheduleController;
import org.springframework.security.core.userdetails.User;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PtScheduleControllerTest {
    private PtScheduleService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(PtScheduleService.class);
        mvc = MockMvcBuilders.standaloneSetup(new PtScheduleController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        User principal = new User("2", "", List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/pt-schedules/request", "/api/pt-schedules"})
    void 중첩_일정의_필수_값_누락은_400(String path) throws Exception {
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("""
                {"trainerId":1,"traineeId":2,"individualSchedules":[{"date":"2026-12-02"}]}
                """)).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "[null]"})
    void 빈_목록과_null_항목은_400(String items) throws Exception {
        mvc.perform(post("/api/pt-schedules/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"trainerId\":1,\"individualSchedules\":" + items + "}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void 로그인_없이_변경하면_401() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(post("/api/pt-schedules/10/approve")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void 타인_일정은_403() throws Exception {
        when(service.approvePtSchedule(2L, 10L)).thenThrow(new ForbiddenOperationException("권한 없음"));
        mvc.perform(post("/api/pt-schedules/10/approve")).andExpect(status().isForbidden());
    }

    @Test
    void 없는_일정은_404() throws Exception {
        when(service.approvePtSchedule(2L, 10L)).thenThrow(new ResourceNotFoundException("일정 없음"));
        mvc.perform(post("/api/pt-schedules/10/approve")).andExpect(status().isNotFound());
    }

    @Test
    void 잘못된_상태는_400() throws Exception {
        when(service.approvePtSchedule(2L, 10L)).thenThrow(new IllegalArgumentException("승인 불가"));
        mvc.perform(post("/api/pt-schedules/10/approve")).andExpect(status().isBadRequest());
    }

    @Test
    void 먼저_변경된_일정과_충돌하면_409() throws Exception {
        when(service.approvePtSchedule(2L, 10L)).thenThrow(
                new org.springframework.dao.OptimisticLockingFailureException("버전 충돌"));
        mvc.perform(post("/api/pt-schedules/10/approve")).andExpect(status().isConflict());
    }

    @Test
    void 정상_신청은_인증된_회원_ID_전달() throws Exception {
        mvc.perform(post("/api/pt-schedules/request").contentType(MediaType.APPLICATION_JSON).content("""
                {"trainerId":1,"individualSchedules":[
                    {"date":"2026-12-02","startTime":"11:00:00","endTime":"12:00:00"}
                ]}
                """)).andExpect(status().isCreated());
        verify(service).requestPtSchedule(eq(2L), any());
    }
}
