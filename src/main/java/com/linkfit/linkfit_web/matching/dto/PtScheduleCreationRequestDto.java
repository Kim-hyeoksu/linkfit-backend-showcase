package com.linkfit.linkfit_web.matching.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PtScheduleCreationRequestDto {

    @NotNull(message = "수강 회원 ID는 필수입니다.")
    @Schema(description = "수강 회원 ID", example = "1")
    private Long traineeId;

    @NotEmpty(message = "등록할 PT 일정을 1개 이상 입력해 주세요.")
    @Valid
    private List<@NotNull IndividualScheduleDto> individualSchedules;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class IndividualScheduleDto {
        @Schema(description = "수업 날짜 (YYYY-MM-DD)", example = "2026-08-01", type = "string")
        @NotNull(message = "수업 날짜는 필수입니다.")
        private LocalDate date;

        @Schema(description = "시작 시간 (HH:mm:ss)", example = "10:00:00", type = "string")
        @NotNull(message = "시작 시간은 필수입니다.")
        private LocalTime startTime;

        @Schema(description = "종료 시간 (HH:mm:ss)", example = "11:00:00", type = "string")
        @NotNull(message = "종료 시간은 필수입니다.")
        private LocalTime endTime;
    }
}
