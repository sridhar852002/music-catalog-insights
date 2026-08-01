package com.ledgercfo.musicinsights.common;

import java.time.Instant;
import java.util.List;

/**
 * The single error shape every non-2xx response uses, so the frontend has exactly one
 * branch to handle.
 *
 * <pre>
 * {
 *   "timestamp": "2026-07-31T10:15:30Z",
 *   "status": 400,
 *   "code": "VALIDATION_FAILED",
 *   "message": "Request validation failed",
 *   "path": "/api/library",
 *   "fieldErrors": [ { "field": "userRating", "message": "must be less than or equal to 5" } ]
 * }
 * </pre>
 */
public record ApiError(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        List<FieldError> fieldErrors) {

    public record FieldError(String field, String message) {
    }

    public static ApiError of(int status, String code, String message, String path) {
        return new ApiError(Instant.now(), status, code, message, path, null);
    }

    public static ApiError of(int status, String code, String message, String path,
                              List<FieldError> fieldErrors) {
        return new ApiError(Instant.now(), status, code, message, path,
                fieldErrors == null || fieldErrors.isEmpty() ? null : fieldErrors);
    }
}
