package com.alphadraft.skeleton.auth;

import com.alphadraft.skeleton.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Issues and reads signed (HS256) tokens. The key comes from configuration, never from code.
@Component
public class TokenService {

    static final String ROLE_CLAIM = "role";

    private final SecretKey key;
    private final Duration lifetime;
    private final Clock clock;

    @Autowired
    public TokenService(@Value("${app.jwt.secret}") String secret,
                        @Value("${app.jwt.expiration-minutes}") long expirationMinutes) {
        this(secret, expirationMinutes, Clock.systemUTC());
    }

    TokenService(String secret, long expirationMinutes, Clock clock) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalArgumentException("app.jwt.secret must be at least 32 bytes long. Set JWT_SECRET.");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.lifetime = Duration.ofMinutes(expirationMinutes);
        this.clock = clock;
    }

    // The issue time is in whole seconds, as the token stores it. It is never earlier than the account's
    // last password change, which User dates at the start of the next second: the session that made the
    // change, or a sign-in a moment later, gets a token that already counts as newer than the change.
    public String issue(User user) {
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant changed = user.getCredentialsChangedAt();
        if (changed != null && changed.isAfter(issuedAt)) {
            issuedAt = changed;
        }
        return Jwts.builder()
                .subject(user.getEmail())
                .claim(ROLE_CLAIM, user.getRole().name())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(issuedAt.plus(lifetime)))
                .signWith(key)
                .compact();
    }

    // Throws a JwtException if the token is malformed, tampered with, or expired.
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
