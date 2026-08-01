package com.ledgercfo.musicinsights.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request/response payloads for {@code /api/auth}. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "email is required")
            @Email(message = "must be a valid email address")
            @Size(max = 254, message = "must be at most 254 characters")
            String email,

            @NotBlank(message = "password is required")
            @Size(min = 8, max = 72,
                    message = "must be between 8 and 72 characters")
            String password,

            @NotBlank(message = "displayName is required")
            @Size(max = 80, message = "must be at most 80 characters")
            String displayName) {
    }

    public record LoginRequest(
            @NotBlank(message = "email is required")
            @Email(message = "must be a valid email address")
            String email,

            @NotBlank(message = "password is required")
            String password) {
    }

    public record AuthResponse(
            String token,
            String tokenType,
            long expiresInSeconds,
            UserResponse user) {
    }

    public record UserResponse(Long id, String email, String displayName) {
    }
}
