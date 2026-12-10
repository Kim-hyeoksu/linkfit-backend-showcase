package com.linkfit.linkfit_web.plan.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class SyncSessionExerciseDto {

    @NotNull(message = "tempId is required")
    private String tempId;

    @NotNull(message = "exerciseId is required")
    private Long exerciseId;

    @NotNull(message = "orderIndex is required")
    private Integer orderIndex;

    @Valid
    private List<SyncSessionSetDto> sets;
}
