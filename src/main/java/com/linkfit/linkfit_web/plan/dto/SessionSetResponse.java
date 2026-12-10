package com.linkfit.linkfit_web.plan.dto;

import com.linkfit.linkfit_web.plan.domain.SessionSetStatus;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class SessionSetResponse {
    private final Long id;
    private final Long sessionExerciseId;
    private final Integer setOrder;
    private final Integer targetReps;
    private final BigDecimal targetWeight;
    private final Integer targetRestSeconds;
    private final Integer reps;
    private final BigDecimal weight;
    private final BigDecimal rpe;
    private final Integer restSeconds;
    private final SessionSetStatus status;
    private final Instant completedAt;
}
