package com.linkfit.linkfit_web.common.exception;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.server.ResponseStatusException;

@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<SimpleErrorResponse> handleOptimisticLock(OptimisticLockingFailureException ex) {
        return buildResponse(HttpStatus.CONFLICT, "다른 요청에서 먼저 변경한 일정입니다. 새로고침 후 다시 시도해 주세요.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<SimpleErrorResponse> handleResponseStatus(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(new SimpleErrorResponse(
                ex.getStatusCode().value(), ex.getReason(), Instant.now()));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<SimpleErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<SimpleErrorResponse> handleForbidden(ForbiddenOperationException ex) {
        return buildResponse(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ValidationErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        List<String> errors =
                ex.getBindingResult().getFieldErrors().stream()
                        .map(GlobalExceptionHandler::formatFieldError)
                        .collect(Collectors.toList());
        ValidationErrorResponse body =
                new ValidationErrorResponse(
                        HttpStatus.BAD_REQUEST.value(),
                        "Request validation failed.",
                        Instant.now(),
                        errors);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<SimpleErrorResponse> handleBadRequest(IllegalArgumentException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<SimpleErrorResponse> handleUnexpected(Exception ex) {
        ex.printStackTrace(); // 서버 콘솔에 에러 출력
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error: " + ex.getMessage());
    }

    private static ResponseEntity<SimpleErrorResponse> buildResponse(HttpStatus status, String message) {
        SimpleErrorResponse body =
                new SimpleErrorResponse(status.value(), message, Instant.now());
        return ResponseEntity.status(status).body(body);
    }

    private static String formatFieldError(FieldError error) {
        return String.format("%s: %s", error.getField(), error.getDefaultMessage());
    }

    public record SimpleErrorResponse(int status, String message, Instant timestamp) {}

    public record ValidationErrorResponse(
            int status, String message, Instant timestamp, List<String> errors) {}
}
