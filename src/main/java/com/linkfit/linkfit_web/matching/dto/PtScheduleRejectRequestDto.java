package com.linkfit.linkfit_web.matching.dto;

import lombok.*;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PtScheduleRejectRequestDto {
    private String rejectReason;
}
