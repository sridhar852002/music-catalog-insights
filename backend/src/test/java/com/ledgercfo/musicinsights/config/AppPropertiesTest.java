package com.ledgercfo.musicinsights.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression coverage for a bug caught in the wild: a trailing newline in an
 * environment-variable-sourced API key made every NVIDIA NIM request fail with
 * {@code "invalid header value"} from {@code java.net.http.HttpClient}, because HTTP
 * header values may not contain CR/LF. The failure was silent from the caller's
 * perspective - {@code isConfigured()} still returned true - so it only surfaced as
 * every AI query mysteriously falling back. {@link AppProperties.Ai} now strips the
 * key on construction so no reader can be handed a value with trailing whitespace.
 */
class AppPropertiesTest {

    private static AppProperties.Ai ai(String apiKey) {
        return new AppProperties.Ai("nvidia-nim", "https://x/v1", apiKey, "z-ai/glm-5.2",
                0.2, 0.7, 2048, 5000, 60000);
    }

    @Test
    @DisplayName("a trailing newline pasted into an env var is stripped")
    void stripsTrailingNewline() {
        assertThat(ai("nvapi-abc123\n").apiKey()).isEqualTo("nvapi-abc123");
    }

    @Test
    @DisplayName("surrounding whitespace of any kind is stripped")
    void stripsSurroundingWhitespace() {
        assertThat(ai("  nvapi-abc123  \r\n").apiKey()).isEqualTo("nvapi-abc123");
    }

    @Test
    @DisplayName("a null key stays null rather than throwing")
    void nullKeyStaysNull() {
        assertThat(ai(null).apiKey()).isNull();
        assertThat(ai(null).isConfigured()).isFalse();
    }

    @Test
    @DisplayName("a key that is only whitespace is treated as not configured")
    void whitespaceOnlyKeyIsNotConfigured() {
        assertThat(ai("   \n").isConfigured()).isFalse();
    }

    @Test
    @DisplayName("a clean key is unaffected and reported as configured")
    void cleanKeyIsUnaffected() {
        AppProperties.Ai config = ai("nvapi-abc123");
        assertThat(config.apiKey()).isEqualTo("nvapi-abc123");
        assertThat(config.isConfigured()).isTrue();
    }
}
