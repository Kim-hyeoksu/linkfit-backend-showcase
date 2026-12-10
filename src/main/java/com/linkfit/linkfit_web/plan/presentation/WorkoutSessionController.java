package com.linkfit.linkfit_web.plan.presentation;

import com.linkfit.linkfit_web.plan.application.WorkoutSessionService;
import com.linkfit.linkfit_web.plan.domain.SessionStatus;
import com.linkfit.linkfit_web.plan.dto.SyncSessionRequest;
import com.linkfit.linkfit_web.plan.dto.WorkoutSessionResponse;
import com.linkfit.linkfit_web.plan.dto.WorkoutSessionSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sessions")
@RequiredArgsConstructor
@Tag(name = "Workout Sessions", description = "운동 세션 조회 및 동기화")
public class WorkoutSessionController {

    private final WorkoutSessionService workoutSessionService;

    @Operation(summary = "세션 조회", description = "세션 메타 + 운동/세트 상태를 조회합니다. (본인 소유만 가능)")
    @GetMapping("/{sessionId}")
    public ResponseEntity<WorkoutSessionResponse> getSession(
            @AuthenticationPrincipal User principal,
            @PathVariable Long sessionId) {
        Long currentUserId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(workoutSessionService.getSession(sessionId, currentUserId));
    }

    @Operation(summary = "세션 목록 조회", description = "현재 로그인한 사용자의 기간(from~to) 내 세션 목록(요약)을 조회합니다.")
    @GetMapping
    public ResponseEntity<List<WorkoutSessionSummaryResponse>> getSessions(
            @AuthenticationPrincipal User principal,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) SessionStatus status,
            @RequestParam(required = false) Boolean isPt) { // PT여부 필터 파라미터 추가
        Long currentUserId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(workoutSessionService.getSessions(currentUserId, from, to, status, isPt));
    }

    @Operation(summary = "세션 삭제", description = "세션과 관련된 모든 운동/세트 기록을 삭제합니다.")
    @DeleteMapping("/{sessionId}")
    public ResponseEntity<Void> deleteSession(
            @AuthenticationPrincipal User principal,
            @PathVariable Long sessionId) {
        Long currentUserId = Long.parseLong(principal.getUsername());
        workoutSessionService.deleteSession(sessionId, currentUserId);
        return ResponseEntity.noContent().build();
    }

    @Operation(
        summary = "운동 세션 일괄 동기화",
        description = "앱에서 로컬로 기록한 완전한 운동 세션(운동+세트)을 한 번에 저장합니다. "
            + "실시간 API 호출을 줄이고 운동 종료 시점에만 서버와 동기화합니다."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "동기화 성공, 세션 ID와 저장된 데이터 반환"),
        @ApiResponse(responseCode = "400", description = "요청 데이터 검증 실패"),
        @ApiResponse(responseCode = "403", description = "권한 없음"),
        @ApiResponse(responseCode = "404", description = "플랜 또는 운동을 찾을 수 없음")
    })
    @PostMapping("/sync")
    public ResponseEntity<WorkoutSessionResponse> syncSession(
            @AuthenticationPrincipal User principal,
            @Valid @RequestBody SyncSessionRequest request) {
        Long currentUserId = Long.parseLong(principal.getUsername());
        return ResponseEntity.ok(workoutSessionService.syncSession(request, currentUserId));
    }
}
