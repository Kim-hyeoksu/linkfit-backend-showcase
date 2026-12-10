package com.linkfit.linkfit_web.plan.dto;

import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class SessionExerciseResponse {
    private final Long sessionExerciseId;
    private final Long exerciseId;
    private final String exerciseName;
    private final String bodyPart;
    private final String exerciseImagePath;
    private final String equipment;
    private final java.util.Map<String, Double> targetMuscles;
    private final Integer orderIndex;
    private final Integer targetSets;
    private final Integer targetReps;
    private final java.math.BigDecimal targetWeight;
    private final Integer targetRestSeconds;
    private final Double completedVolume;
    private final List<SessionSetResponse> sets;
}
