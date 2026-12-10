package com.linkfit.linkfit_web.matching.dto;

import lombok.*;
import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PtScheduleResponseDto {
    private Long id;
    private Long trainerId;
    private String trainerName;
    private Long traineeId;
    private String traineeName;
    private String traineeRealName;
    private String traineeProfileImage;
    private LocalDate scheduleDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private String status;
    private String requestedBy;
    private String rejectReason;
    private LocalDate reProposedDate;
    private LocalTime reProposedStartTime;
    private LocalTime reProposedEndTime;
}

