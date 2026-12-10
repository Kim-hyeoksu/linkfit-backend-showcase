package com.linkfit.linkfit_web.matching;

import com.linkfit.linkfit_web.matching.domain.PtSchedule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.*;

class PtScheduleDomainTest {
    @ParameterizedTest
    @ValueSource(strings = {"SCHEDULED", "COMPLETED", "CANCELLED", "EXPIRED", "REJECTED"})
    void 종료_상태를_대기_상태처럼_처리하지_않음(String status) {
        PtSchedule schedule = PtSchedule.builder().status(status).build();
        assertThatThrownBy(schedule::approve).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> schedule.reject(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> schedule.rePropose(LocalDate.now(), LocalTime.NOON, LocalTime.of(13, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(schedule::acceptReProposal).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(schedule::expire).isInstanceOf(IllegalArgumentException.class);
        assertThat(schedule.getStatus()).isEqualTo(status);
    }

    @Test
    void 불완전한_재제안은_확정되지_않음() {
        PtSchedule schedule = PtSchedule.builder().status("RE_PROPOSED").build();
        assertThatThrownBy(schedule::acceptReProposal).isInstanceOf(IllegalArgumentException.class);
        assertThat(schedule.getStatus()).isEqualTo("RE_PROPOSED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"REQUESTED", "RE_PROPOSED", "COMPLETED", "CANCELLED", "EXPIRED", "REJECTED"})
    void 확정_일정만_일반_수정_허용(String status) {
        PtSchedule schedule = PtSchedule.builder().status(status).build();
        assertThatThrownBy(() -> schedule.update(LocalDate.of(2026, 12, 2), LocalTime.NOON, LocalTime.of(13, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
