package com.ledgercfo.musicinsights.auth;

import com.ledgercfo.musicinsights.config.AppProperties;
import com.ledgercfo.musicinsights.user.User;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("test-secret-key-that-is-long-enough-for-hs256!".getBytes());

    private static AppProperties props(String secret, String issuer, long minutes) {
        return new AppProperties(
                new AppProperties.Jwt(secret, issuer, minutes),
                new AppProperties.Cors(java.util.List.of("http://localhost:3000")),
                new AppProperties.Itunes("https://itunes.apple.com", "US", 3000, 8000, 10, 500),
                new AppProperties.Ai("nvidia-nim", "https://x/v1", "", "z-ai/glm-5.2",
                        0.2, 0.7, 2048, 5000, 60000));
    }

    private static User user(long id) {
        User u = new User("demo@example.com", "hash", "Demo User");
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    @Test
    @DisplayName("a generated token round-trips with its claims intact")
    void roundTripsClaims() {
        JwtService service = new JwtService(props(SECRET, "music-insights", 60));

        Claims claims = service.parseToken(service.generateToken(user(42L)));

        assertThat(claims).isNotNull();
        assertThat(claims.getSubject()).isEqualTo("42");
        assertThat(claims.get("email", String.class)).isEqualTo("demo@example.com");
        assertThat(claims.get("name", String.class)).isEqualTo("Demo User");
    }

    @Test
    @DisplayName("a token signed with a different key is rejected")
    void rejectsForeignSignature() {
        JwtService issuer = new JwtService(props(SECRET, "music-insights", 60));
        String otherSecret = Base64.getEncoder()
                .encodeToString("a-completely-different-key-of-sufficient-size".getBytes());
        JwtService verifier = new JwtService(props(otherSecret, "music-insights", 60));

        assertThat(verifier.parseToken(issuer.generateToken(user(1L)))).isNull();
    }

    @Test
    @DisplayName("a token from a different issuer is rejected")
    void rejectsForeignIssuer() {
        JwtService issuer = new JwtService(props(SECRET, "someone-else", 60));
        JwtService verifier = new JwtService(props(SECRET, "music-insights", 60));

        assertThat(verifier.parseToken(issuer.generateToken(user(1L)))).isNull();
    }

    @Test
    @DisplayName("an expired token is rejected")
    void rejectsExpiredToken() {
        // Negative expiry puts the token's exp in the past the moment it is minted.
        JwtService service = new JwtService(props(SECRET, "music-insights", -1));
        assertThat(service.parseToken(service.generateToken(user(1L)))).isNull();
    }

    @Test
    @DisplayName("garbage input is rejected without throwing")
    void rejectsGarbage() {
        JwtService service = new JwtService(props(SECRET, "music-insights", 60));

        assertThat(service.parseToken("not.a.jwt")).isNull();
        assertThat(service.parseToken("")).isNull();
        assertThat(service.parseToken("a")).isNull();
    }

    @Test
    @DisplayName("a secret shorter than 256 bits fails fast at construction")
    void rejectsWeakSecret() {
        assertThatThrownBy(() -> new JwtService(props("short", "music-insights", 60)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    @DisplayName("a long raw (non-base64) passphrase is accepted")
    void acceptsRawPassphrase() {
        String raw = "this-is-a-raw-passphrase-well-over-thirty-two-bytes-long";
        JwtService service = new JwtService(props(raw, "music-insights", 60));

        assertThat(service.parseToken(service.generateToken(user(7L))).getSubject())
                .isEqualTo("7");
    }
}
