package com.linkfit.linkfit_web.plan.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class SyncSessionSetDto {

    @NotNull(message = "tempId is required")
    private String tempId;

    @NotNull(message = "setOrder is required")
    private Integer setOrder;

    private Integer targetReps;
    private BigDecimal targetWeight;
    private Integer targetRestSeconds;

    private Integer reps;
    private BigDecimal weight;
    private BigDecimal rpe;
    private Integer restSeconds;

    @NotNull(message = "status is required")
    private String status;

    private Instant completedAt;
}
