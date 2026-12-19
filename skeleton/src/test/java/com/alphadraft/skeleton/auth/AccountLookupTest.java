package com.alphadraft.skeleton.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// The filter's account check: cached for half a minute, and cleared when a password changes.
class AccountLookupTest {

    private static final String EMAIL = "player@example.com";

    private UserRepository users;
    private AtomicLong nanos;
    private AccountLookup lookup;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        nanos = new AtomicLong(1_000_000_000L);
        lookup = new AccountLookup(users, nanos::get);
    }

    private void passSeconds(long seconds) {
        nanos.addAndGet(seconds * 1_000_000_000L);
    }

    @Test
    void anAnswerIsReusedForHalfAMinuteThenReadAgain() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(new User(EMAIL, "hash", Role.PLAYER)));

        lookup.find(EMAIL);
        passSeconds(29);
        lookup.find(EMAIL);
        verify(users, times(1)).findByEmail(EMAIL);

        passSeconds(2);
        lookup.find(EMAIL);
        verify(users, times(2)).findByEmail(EMAIL);
    }

    @Test
    void aMissingAccountIsReportedAsEmpty() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertTrue(lookup.find(EMAIL).isEmpty());
    }

    @Test
    void forgettingAnAccountReadsItAgainOnTheNextRequest() {
        User user = new User(EMAIL, "hash", Role.PLAYER);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        assertEquals(Role.PLAYER, lookup.find(EMAIL).orElseThrow().role());

        user.promoteToAdmin();
        lookup.forget(EMAIL);

        assertEquals(Role.ADMIN, lookup.find(EMAIL).orElseThrow().role());
        verify(users, times(2)).findByEmail(EMAIL);
    }

    // A request that read the row before a password change committed must not keep that answer.
    @Test
    void aLookupThatOverlapsAPasswordChangeIsNotKept() {
        User user = new User(EMAIL, "hash", Role.PLAYER);
        when(users.findByEmail(EMAIL)).thenAnswer(invocation -> {
            // The change commits while this lookup is still reading.
            passSeconds(1);
            lookup.forget(EMAIL);
            return Optional.of(user);
        }).thenReturn(Optional.of(user));

        lookup.find(EMAIL);
        lookup.find(EMAIL);

        verify(users, times(2)).findByEmail(EMAIL);
    }

    @Test
    void anAccountAcceptsTokensFromItsLastPasswordChangeOn() {
        User user = new User(EMAIL, "hash", Role.PLAYER);
        user.changePasswordHash("new hash", java.time.Instant.parse("2026-12-17T15:00:00.400Z"));
        AccountLookup.Account account = new AccountLookup.Account(Role.PLAYER, user.getCredentialsChangedAt());

        assertFalse(account.accepts(java.time.Instant.parse("2026-12-17T15:00:00Z")));
        assertTrue(account.accepts(java.time.Instant.parse("2026-12-17T15:00:01Z")));
        assertTrue(new AccountLookup.Account(Role.PLAYER, null).accepts(null));
    }
}
