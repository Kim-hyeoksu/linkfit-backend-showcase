package com.linkfit.linkfit_web.matching.dto;

import com.linkfit.linkfit_web.plan.dto.WorkoutSessionResponse;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * PT 일정 상세 조회를 위한 응답 DTO 클래스입니다.
 * 기존 PT 일정 정보와 함께 해당 수업 중에 수행된 상세 운동 세션 기록을 포함하여 제공합니다.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PtScheduleDetailResponseDto {
    // PT 일정 고유 식별자
    private Long id;

    // 담당 트레이너 식별자
    private Long trainerId;

    // 담당 트레이너 이름
    private String trainerName;

    // 대상 회원(트레이니) 식별자
    private Long traineeId;

    // 대상 회원(트레이니) 이름
    private String traineeName;

    // 대상 회원(트레이니) 실명 (매칭 정보 상의 real_name)
    private String traineeRealName;

    // 대상 회원 프로필 이미지 URL
    private String traineeProfileImage;

    // PT 일정 날짜
    private LocalDate scheduleDate;

    // PT 시작 시간
    private LocalTime startTime;

    // PT 종료 시간
    private LocalTime endTime;

    // PT 일정 예약 상태 (SCHEDULED, COMPLETED)
    private String status;
    
    // 해당 PT 일정 중에 진행한 회원의 상세 운동 세션 기록 (매칭된 세션이 없을 경우 null)
    private WorkoutSessionResponse workoutSession;
}
