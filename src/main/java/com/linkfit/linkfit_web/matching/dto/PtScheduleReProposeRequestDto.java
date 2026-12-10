package com.linkfit.linkfit_web.matching.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PtScheduleReProposeRequestDto {

    @NotNull(message = "재제안 날짜는 필수입니다.")
    private LocalDate reProposedDate;

    @NotNull(message = "재제안 시작 시간은 필수입니다.")
    private LocalTime reProposedStartTime;

    @NotNull(message = "재제안 종료 시간은 필수입니다.")
    private LocalTime reProposedEndTime;
}
