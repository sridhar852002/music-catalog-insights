package com.ledgercfo.musicinsights.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Single typed binding for everything under the {@code app.*} prefix.
 *
 * <p>Using one record tree (instead of scattered {@code @Value} fields) means a bad or
 * missing configuration value fails at startup with a clear message rather than at the
 * first request.
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Cors cors, Itunes itunes, Ai ai) {

    public record Jwt(
            @NotBlank String secret,
            @NotBlank String issuer,
            @Positive long expirationMinutes) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Itunes(
            @NotBlank String baseUrl,
            @NotBlank String country,
            @Positive int connectTimeoutMs,
            @Positive int readTimeoutMs,
            @Positive int cacheTtlMinutes,
            @Positive int cacheMaxEntries) {
    }

    public record Ai(
            String provider,
            @NotBlank String baseUrl,
            /* Blank is legal: the AI feature then runs on its deterministic fallback. */
            String apiKey,
            @NotBlank String model,
            double temperature,
            double topP,
            @Positive int maxTokens,
            @Positive int connectTimeoutMs,
            @Positive int readTimeoutMs) {

        public boolean isConfigured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }
}
