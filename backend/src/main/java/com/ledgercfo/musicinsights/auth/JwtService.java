package com.ledgercfo.musicinsights.auth;

import com.ledgercfo.musicinsights.config.AppProperties;
import com.ledgercfo.musicinsights.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/** Issues and verifies the HS256 access tokens used for stateless authentication. */
@Service
public class JwtService {

    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_NAME = "name";

    private final SecretKey key;
    private final String issuer;
    private final Duration expiration;

    public JwtService(AppProperties properties) {
        AppProperties.Jwt jwt = properties.jwt();
        this.key = Keys.hmacShaKeyFor(decodeSecret(jwt.secret()));
        this.issuer = jwt.issuer();
        this.expiration = Duration.ofMinutes(jwt.expirationMinutes());
    }

    /**
     * Accepts either a base64-encoded secret (preferred, and what the samples use) or a
     * raw string, so an operator setting {@code APP_JWT_SECRET} to a long passphrase
     * still gets a working &mdash; and still 256-bit-or-better &mdash; key.
     */
    private static byte[] decodeSecret(String secret) {
        try {
            byte[] decoded = Decoders.BASE64.decode(secret);
            if (decoded.length >= 32) {
                return decoded;
            }
        } catch (DecodingException | IllegalArgumentException ignored) {
            // Not base64 - fall through to the raw-bytes interpretation.
        }
        byte[] raw = secret.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (raw.length < 32) {
            throw new IllegalStateException(
                    "app.jwt.secret must decode to at least 32 bytes (256 bits) for HS256");
        }
        return raw;
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_NAME, user.getDisplayName())
                .issuer(issuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiration)))
                .signWith(key)
                .compact();
    }

    /**
     * @return the parsed claims, or {@code null} if the token is absent, malformed,
     * expired, or signed with a different key. Callers treat {@code null} as "no
     * authentication" rather than as an error, so a stale token simply leaves the
     * request anonymous.
     */
    public Claims parseToken(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }

    public long getExpirationSeconds() {
        return expiration.toSeconds();
    }
}
