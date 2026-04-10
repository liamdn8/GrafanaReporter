package com.liamdn.grafanareporter.controller;

import com.liamdn.grafanareporter.dto.ErrorResponse;
import com.liamdn.grafanareporter.exception.GrafanaAuthException;
import com.liamdn.grafanareporter.exception.ReportNotFoundException;
import com.liamdn.grafanareporter.exception.ReportTimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import javax.validation.ValidationException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(ValidationException ex) {
        log.warn("Validation error: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse("VALIDATION_ERROR", sanitize(ex.getMessage())));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("Validation failed");
        log.warn("Validation error: {}", message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse("VALIDATION_ERROR", sanitize(message)));
    }

    @ExceptionHandler(GrafanaAuthException.class)
    public ResponseEntity<ErrorResponse> handleGrafanaAuthException(GrafanaAuthException ex) {
        log.error("Grafana auth failure for connection '{}' at endpoint '{}' (HTTP {})",
                ex.getConnectionName(), ex.getEndpoint(), ex.getStatusCode());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ErrorResponse("GRAFANA_AUTH_ERROR",
                        "Grafana authentication failed for connection '" + ex.getConnectionName() + "'"));
    }

    @ExceptionHandler(ReportTimeoutException.class)
    public ResponseEntity<ErrorResponse> handleReportTimeoutException(ReportTimeoutException ex) {
        log.error("Report generation timed out: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
                .body(new ErrorResponse("REPORT_TIMEOUT", sanitize(ex.getMessage())));
    }

    @ExceptionHandler(ReportNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleReportNotFoundException(ReportNotFoundException ex) {
        log.warn("Report not found: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("REPORT_NOT_FOUND", sanitize(ex.getMessage())));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnhandledException(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse("INTERNAL_ERROR", "An unexpected error occurred"));
    }

    /**
     * Strips any Grafana token patterns from error messages to prevent token leakage.
     */
    private String sanitize(String message) {
        if (message == null) {
            return "An error occurred";
        }
        return message.replaceAll("glsa_[A-Za-z0-9_]+", "[REDACTED]")
                .replaceAll("Bearer\\s+[A-Za-z0-9_.\\-]+", "Bearer [REDACTED]");
    }
}
