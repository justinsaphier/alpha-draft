package com.alphadraft.skeleton.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import io.jsonwebtoken.JwtException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

class TokenServiceTest {

    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";
    private static final User USER = new User("player@example.com", "hash", Role.PLAYER);

    @Test
    void tokenCarriesTheEmailAndRole() {
        TokenService tokens = new TokenService(SECRET, 60);

        var claims = tokens.parse(tokens.issue(USER));

        assertEquals("player@example.com", claims.getSubject());
        assertEquals("PLAYER", claims.get(TokenService.ROLE_CLAIM, String.class));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String forged = new TokenService("another-secret-that-is-also-at-least-32-bytes", 60).issue(USER);

        assertThrows(JwtException.class, () -> new TokenService(SECRET, 60).parse(forged));
    }

    @Test
    void expiredTokenIsRejected() {
        TokenService tokens = new TokenService(SECRET, -1);

        assertThrows(JwtException.class, () -> tokens.parse(tokens.issue(USER)));
    }

    @Test
    void shortSecretFailsFast() {
        assertThrows(IllegalArgumentException.class, () -> new TokenService("too-short", 60));
    }

    @Test
    void aThirtyDayTokenExpiresThirtyDaysAfterItWasIssued() {
        var claims = new TokenService(SECRET, 43_200).parse(new TokenService(SECRET, 43_200).issue(USER));

        assertEquals(Duration.ofDays(30),
                Duration.between(claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant()));
    }

    // The session that changes a password gets its new token in the same second. That token must count
    // as newer than the change, while a token issued moments before the change must not.
    @Test
    void aTokenIssuedInTheSameSecondAsAPasswordChangeStillWorksAndTheOneBeforeItDoesNot() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS).plusMillis(400);
        User user = new User("player@example.com", "hash", Role.PLAYER);
        String before = new TokenService(SECRET, 60, Clock.fixed(now.minusMillis(300), ZoneOffset.UTC)).issue(user);

        user.changePasswordHash("new hash", now);
        TokenService sameSecond = new TokenService(SECRET, 60, Clock.fixed(now.plusMillis(100), ZoneOffset.UTC));
        String after = sameSecond.issue(user);

        Instant beforeIssued = sameSecond.parse(before).getIssuedAt().toInstant();
        Instant afterIssued = sameSecond.parse(after).getIssuedAt().toInstant();
        assertFalse(user.acceptsTokenIssuedAt(beforeIssued));
        assertTrue(user.acceptsTokenIssuedAt(afterIssued));
        // The new token may be dated up to a second ahead; the parser accepts it.
        assertEquals(user.getCredentialsChangedAt(), afterIssued);
    }
}
