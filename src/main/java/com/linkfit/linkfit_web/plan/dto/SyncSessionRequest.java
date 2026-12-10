package com.linkfit.linkfit_web.plan.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class SyncSessionRequest {

    @NotNull(message = "planId is required")
    private Long planId;

    // 운동 세션이 동기화될 때 매핑할 PT 일정 식별자 (개인 운동인 경우 null 허용)
    private Long ptScheduleId;

    @NotNull(message = "startedAt is required")
    private Instant startedAt;

    @NotNull(message = "endedAt is required")
    private Instant endedAt;

    private String memo;

    @Valid
    private List<SyncSessionExerciseDto> exercises;
}
