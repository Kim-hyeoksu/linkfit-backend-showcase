package com.linkfit.linkfit_web.matching.presentation;

import com.linkfit.linkfit_web.matching.application.PtScheduleService;
import com.linkfit.linkfit_web.matching.dto.PtScheduleCreationRequestDto;
import com.linkfit.linkfit_web.matching.dto.PtScheduleUpdateRequestDto;
import com.linkfit.linkfit_web.matching.dto.PtScheduleResponseDto;
// PT 일정 상세 조회를 위한 DTO를 임포트합니다.
import com.linkfit.linkfit_web.matching.dto.PtScheduleDetailResponseDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "PT Schedule", description = "PT 일정 관리 API")
@RestController
@RequestMapping("/api/pt-schedules")
@RequiredArgsConstructor
public class PtScheduleController {

    private final PtScheduleService ptScheduleService;

    @Operation(summary = "PT 일정 등록", description = "회원들의 PT 일정을 개별 혹은 일괄 반복으로 등록합니다. (트레이너 전용)")
    @PostMapping
    public ResponseEntity<Void> createSchedules(
            @AuthenticationPrincipal User principal,
            @Valid @RequestBody PtScheduleCreationRequestDto request) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long trainerId = Long.parseLong(principal.getUsername());
        ptScheduleService.createSchedules(trainerId, request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @Operation(summary = "트레이너 일정 조회 (필터링 지원)", description = "본인이 등록한 PT 일정 목록을 필터링 조건에 따라 조회합니다. (트레이너 전용)")
    @GetMapping
    public ResponseEntity<List<PtScheduleResponseDto>> getTrainerSchedules(
            @AuthenticationPrincipal User principal,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate scheduleDate,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long traineeId,
            @RequestParam(required = false) String searchQuery) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long trainerId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(ptScheduleService.getTrainerSchedules(trainerId, scheduleDate, startDate, endDate, traineeId, searchQuery));
    }

    @Operation(summary = "트레이너 오늘 일정 조회", description = "본인이 등록한 오늘의 PT 일정 목록을 조회합니다. (트레이너 전용)")
    @GetMapping("/trainer/today")
    public ResponseEntity<List<PtScheduleResponseDto>> getTodayTrainerSchedules(@AuthenticationPrincipal User principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long trainerId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(ptScheduleService.getTodayTrainerSchedules(trainerId));
    }

    @Operation(summary = "PT 일정 수정", description = "확정된 PT 일정의 날짜와 시각을 수정합니다. (등록한 트레이너만 가능)")
    @PutMapping("/{scheduleId}")
    public ResponseEntity<Void> updateSchedule(
            @AuthenticationPrincipal User principal,
            @PathVariable Long scheduleId,
            @Valid @RequestBody PtScheduleUpdateRequestDto request) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long trainerId = Long.parseLong(principal.getUsername());
        ptScheduleService.updateSchedule(trainerId, scheduleId, request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "PT 일정 삭제", description = "등록된 PT 일정을 삭제합니다. (등록한 트레이너만 가능)")
    @DeleteMapping("/{scheduleId}")
    public ResponseEntity<Void> deleteSchedule(
            @AuthenticationPrincipal User principal,
            @PathVariable Long scheduleId) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long trainerId = Long.parseLong(principal.getUsername());
        ptScheduleService.deleteSchedule(trainerId, scheduleId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "PT 일정 상세 조회", description = "단일 PT 일정의 상세 정보 및 당일 연동된 운동 세션 기록을 조회합니다. (관련 당사자만 가능)")
    @GetMapping("/{scheduleId}")
    public ResponseEntity<PtScheduleDetailResponseDto> getScheduleDetail(
            @AuthenticationPrincipal User principal,
            @PathVariable Long scheduleId) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long userId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(ptScheduleService.getScheduleDetail(userId, scheduleId));
    }

    @Operation(summary = "회원 본인의 PT 일정 조회 (기간 필터링 지원)", description = "로그인한 회원 본인의 PT 일정 목록을 기간 조건에 따라 조회합니다. (회원 전용)")
    @GetMapping("/trainee")
    public ResponseEntity<List<PtScheduleResponseDto>> getTraineeSchedules(
            @AuthenticationPrincipal User principal,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate endDate) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long traineeId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(ptScheduleService.getTraineeSchedules(traineeId, startDate, endDate));
    }

    @Operation(summary = "PT 일정 요청 신청", description = "회원이 원하는 날짜와 시간으로 PT 일정을 신청합니다. (회원 전용)")
    @PostMapping("/request")
    public ResponseEntity<PtScheduleResponseDto> requestPtSchedule(
            @AuthenticationPrincipal User principal,
            @Valid @RequestBody com.linkfit.linkfit_web.matching.dto.PtScheduleRequestDto request) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long traineeId = Long.parseLong(principal.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(ptScheduleService.requestPtSchedule(traineeId, request));
    }

    @Operation(summary = "승인 대기 중인 PT 일정 요청 목록 조회", description = "로그인한 사용자와 관련된 승인 대기 중인 PT 일정 요청 목록을 조회합니다.")
    @GetMapping("/pending")
    public ResponseEntity<List<PtScheduleResponseDto>> getPendingPtSchedules(
            @AuthenticationPrincipal User principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long userId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(ptScheduleService.getPendingPtSchedules(userId));
    }

    @Operation(summary = "PT 일정 요청 승인", description = "트레이너가 회원의 PT 일정 요청을 승인합니다. (트레이너 전용)")
    @PostMapping("/{scheduleId}/approve")
    public ResponseEntity<PtScheduleResponseDto> approvePtSchedule(
            @AuthenticationPrincipal User principal,
            @PathVariable Long scheduleId) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long trainerId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(ptScheduleService.approvePtSchedule(trainerId, scheduleId));
    }

    @Operation(summary = "PT 일정 요청 거절", description = "PT 일정 요청을 거절합니다.")
    @PostMapping("/{scheduleId}/reject")
    public ResponseEntity<PtScheduleResponseDto> rejectPtSchedule(
            @AuthenticationPrincipal User principal,
            @PathVariable Long scheduleId,
            @RequestBody(required = false) com.linkfit.linkfit_web.matching.dto.PtScheduleRejectRequestDto request) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long userId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(ptScheduleService.rejectPtSchedule(userId, scheduleId, request));
    }

    @Operation(summary = "PT 일정 변경 대안 일시 재제안", description = "트레이너가 회원의 PT 일정 요청에 대해 다른 날짜/시간으로 재제안합니다. (트레이너 전용)")
    @PostMapping("/{scheduleId}/re-propose")
    public ResponseEntity<PtScheduleResponseDto> reProposePtSchedule(
            @AuthenticationPrincipal User principal,
            @PathVariable Long scheduleId,
            @Valid @RequestBody com.linkfit.linkfit_web.matching.dto.PtScheduleReProposeRequestDto request) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long trainerId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(ptScheduleService.reProposePtSchedule(trainerId, scheduleId, request));
    }

    @Operation(summary = "트레이너 재제안 수락", description = "회원이 트레이너의 변경 재제안을 수락하여 확정 일정으로 업데이트합니다. (회원 전용)")
    @PostMapping("/{scheduleId}/accept-reproposal")
    public ResponseEntity<PtScheduleResponseDto> acceptReProposal(
            @AuthenticationPrincipal User principal,
            @PathVariable Long scheduleId) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        Long traineeId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(ptScheduleService.acceptReProposal(traineeId, scheduleId));
    }
}
