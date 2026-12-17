package com.alphadraft.skeleton.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

// The filter signs a request in only while its token still speaks for the account.
class JwtAuthenticationFilterTest {

    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";
    private static final String EMAIL = "player@example.com";

    private final TokenService tokens = new TokenService(SECRET, 60);
    private final AccountLookup accounts = mock(AccountLookup.class);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private Authentication filter(String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/leagues");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        new JwtAuthenticationFilter(tokens, accounts).doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private static String role(Authentication authentication) {
        return authentication.getAuthorities().iterator().next().getAuthority();
    }

    @Test
    void aCurrentTokenSignsInWithTheAccountsRoleAsItIsNow() throws Exception {
        String token = tokens.issue(new User(EMAIL, "hash", Role.PLAYER));
        when(accounts.find(EMAIL)).thenReturn(Optional.of(new AccountLookup.Account(Role.ADMIN, null)));

        Authentication authentication = filter(token);

        assertEquals(EMAIL, authentication.getName());
        assertEquals("ROLE_ADMIN", role(authentication));
    }

    @Test
    void aTokenFromBeforeThePasswordChangeStaysAnonymous() throws Exception {
        String token = tokens.issue(new User(EMAIL, "hash", Role.PLAYER));
        Instant changedLater = Instant.now().plusSeconds(5);
        when(accounts.find(EMAIL)).thenReturn(Optional.of(new AccountLookup.Account(Role.PLAYER, changedLater)));

        assertNull(filter(token));
    }

    @Test
    void aTokenForADeletedAccountStaysAnonymous() throws Exception {
        String token = tokens.issue(new User(EMAIL, "hash", Role.PLAYER));
        when(accounts.find(EMAIL)).thenReturn(Optional.empty());

        assertNull(filter(token));
    }

    // A database outage must show up as errors from the endpoints, not as everyone being signed out.
    @Test
    void whenTheDatabaseDoesNotAnswerTheTokensOwnRoleIsUsed() throws Exception {
        String token = tokens.issue(new User(EMAIL, "hash", Role.PLAYER));
        when(accounts.find(EMAIL)).thenThrow(new DataAccessResourceFailureException("database paused"));

        assertEquals("ROLE_PLAYER", role(filter(token)));
    }
}
