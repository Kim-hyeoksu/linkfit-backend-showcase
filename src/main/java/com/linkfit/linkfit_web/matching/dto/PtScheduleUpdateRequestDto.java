package com.linkfit.linkfit_web.matching.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * PT 일정 수정 요청 DTO입니다.
 * 날짜 및 시작/종료 시각을 변경할 수 있습니다.
 */
@Getter
@NoArgsConstructor
public class PtScheduleUpdateRequestDto {

    /** 변경할 수업 날짜 (yyyy-MM-dd) */
    @NotNull(message = "수업 날짜는 필수입니다.")
    private LocalDate scheduleDate;

    /** 변경할 수업 시작 시각 (HH:mm 또는 HH:mm:ss) */
    @NotNull(message = "시작 시간은 필수입니다.")
    private LocalTime startTime;

    /** 변경할 수업 종료 시각 (HH:mm 또는 HH:mm:ss) */
    @NotNull(message = "종료 시간은 필수입니다.")
    private LocalTime endTime;
}

