package com.linkfit.linkfit_web.plan.dto;

import com.linkfit.linkfit_web.plan.domain.SessionStatus;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class WorkoutSessionSummaryResponse {
    private final Long id;
    private final Long planId;
    private final String planTitle;
    private final Long programId;
    private final String programName;
    private final Long userId;
    private final SessionStatus status;
    private final LocalDate sessionDate;
    private final Instant startedAt;
    private final Instant endedAt;
    private final Long totalDurationSeconds;
    private final Double totalVolume;
    private final String memo;
    private final Long ptScheduleId; // PT일정 매핑 ID 추가
}
