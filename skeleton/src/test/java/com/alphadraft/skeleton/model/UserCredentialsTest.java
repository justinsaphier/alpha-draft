package com.alphadraft.skeleton.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

// A password change retires every token issued before it, at whole-second precision.
class UserCredentialsTest {

    private static final Instant CHANGE = Instant.parse("2026-12-17T15:00:00.400Z");

    @Test
    void anAccountWhosePasswordNeverChangedAcceptsAnyToken() {
        User user = new User("player@example.com", "hash", Role.PLAYER);

        assertNull(user.getCredentialsChangedAt());
        assertTrue(user.acceptsTokenIssuedAt(Instant.parse("2020-01-01T00:00:00Z")));
        assertTrue(user.acceptsTokenIssuedAt(null));
    }

    @Test
    void aChangeIsDatedAtTheStartOfTheNextSecond() {
        User user = new User("player@example.com", "hash", Role.PLAYER);

        user.changePasswordHash("new hash", CHANGE);

        assertEquals("new hash", user.getPasswordHash());
        assertEquals(Instant.parse("2026-12-17T15:00:01Z"), user.getCredentialsChangedAt());
    }

    @Test
    void tokensFromBeforeTheChangeAreRefusedEvenInTheSameSecond() {
        User user = new User("player@example.com", "hash", Role.PLAYER);
        user.changePasswordHash("new hash", CHANGE);

        // A token carries whole seconds: one issued at 15:00:00.100, before the change, says 15:00:00.
        assertFalse(user.acceptsTokenIssuedAt(Instant.parse("2026-12-17T15:00:00Z")));
        assertFalse(user.acceptsTokenIssuedAt(Instant.parse("2026-12-16T09:00:00Z")));
        assertFalse(user.acceptsTokenIssuedAt(null));
        assertTrue(user.acceptsTokenIssuedAt(Instant.parse("2026-12-17T15:00:01Z")));
        assertTrue(user.acceptsTokenIssuedAt(Instant.parse("2026-12-18T09:00:00Z")));
    }

    @Test
    void twoChangesInOneSecondStillRetireTheTokenInBetween() {
        User user = new User("player@example.com", "hash", Role.PLAYER);
        user.changePasswordHash("first", CHANGE);
        Instant afterFirst = user.getCredentialsChangedAt();

        user.changePasswordHash("second", CHANGE.plusMillis(300));

        assertEquals(afterFirst.plusSeconds(1), user.getCredentialsChangedAt());
        assertFalse(user.acceptsTokenIssuedAt(afterFirst), "a token issued after the first change but before the second");
    }
}
