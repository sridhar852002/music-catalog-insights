package com.ledgercfo.musicinsights.common;

import org.springframework.http.HttpStatus;

/**
 * Base class for every error this application raises deliberately.
 *
 * <p>Carrying the {@link HttpStatus} and a stable machine-readable {@code code} on the
 * exception lets {@link GlobalExceptionHandler} translate any of them uniformly, so
 * controllers and services never touch {@code ResponseEntity} for error paths.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public ApiException(HttpStatus status, String code, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    // --- Concrete cases -------------------------------------------------------------

    public static class NotFound extends ApiException {
        public NotFound(String message) {
            super(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
        }
    }

    public static class Conflict extends ApiException {
        public Conflict(String message) {
            super(HttpStatus.CONFLICT, "CONFLICT", message);
        }
    }

    public static class BadRequest extends ApiException {
        public BadRequest(String message) {
            super(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
        }
    }

    public static class Unauthorized extends ApiException {
        public Unauthorized(String message) {
            super(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
        }
    }

    /** An upstream dependency (iTunes, NVIDIA NIM) failed or timed out. */
    public static class UpstreamUnavailable extends ApiException {
        public UpstreamUnavailable(String message, Throwable cause) {
            super(HttpStatus.SERVICE_UNAVAILABLE, "UPSTREAM_UNAVAILABLE", message, cause);
        }
    }
}
