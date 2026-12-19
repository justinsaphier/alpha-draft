package com.alphadraft.skeleton.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.alphadraft.skeleton.league.Notifier;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// Forgotten passwords: a one-time emailed link that expires, and password changes for a signed-in player.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:password-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000",
    "app.frontend-url=https://alphadraft.example"
})
class PasswordServiceTest {

    @Autowired PasswordService passwords;
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired PasswordResetTokenRepository tokens;
    @Autowired PasswordEncoder encoder;
    @MockitoBean Notifier notifier;

    private User account(String email) {
        return users.save(new User(email, encoder.encode("old password"), Role.PLAYER));
    }

    // Asks for a reset and pulls the token out of the emailed link.
    private String requestAndReadToken(String email) {
        passwords.requestReset(email);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notifier).send(eq(email), anyString(), body.capture());
        Matcher link = Pattern.compile("https://alphadraft\\.example/reset-password\\?token=([A-Za-z0-9_-]+)").matcher(body.getValue());
        assertTrue(link.find(), "the email holds a reset link to the frontend");
        return link.group(1);
    }

    @Test
    void aResetLinkSetsANewPasswordOnce() {
        account("reset@example.com");
        String token = requestAndReadToken("reset@example.com");

        passwords.resetPassword(token, "brand new password");

        assertEquals("reset@example.com", auth.signIn(new AuthRequest("reset@example.com", "brand new password")).email());
        assertThrows(InvalidCredentialsException.class, () -> auth.signIn(new AuthRequest("reset@example.com", "old password")));
        assertThrows(InvalidResetTokenException.class, () -> passwords.resetPassword(token, "another password"),
                "a link works only once");
    }

    @Test
    void onlyAHashOfTheTokenIsStored() {
        User user = account("hashed@example.com");
        String token = requestAndReadToken("hashed@example.com");
        PasswordResetToken stored = tokens.findAll().stream().filter(t -> t.getUserId() == user.getId()).findFirst().orElseThrow();
        assertEquals(PasswordService.hash(token), stored.getTokenHash());
        assertTrue(!stored.getTokenHash().contains(token));
    }

    @Test
    void anUnknownEmailSendsNothing() {
        passwords.requestReset("nobody-here@example.com");
        verify(notifier, never()).send(eq("nobody-here@example.com"), anyString(), anyString());
    }

    @Test
    void anExpiredLinkIsRefused() {
        User user = account("expired@example.com");
        tokens.save(new PasswordResetToken(user.getId(), PasswordService.hash("old-token"), Instant.now().minusSeconds(1)));
        assertThrows(InvalidResetTokenException.class, () -> passwords.resetPassword("old-token", "brand new password"));
    }

    @Test
    void aShortNewPasswordIsRefusedAndTheLinkStillWorks() {
        account("short@example.com");
        String token = requestAndReadToken("short@example.com");
        assertThrows(InvalidSignUpException.class, () -> passwords.resetPassword(token, "short"));
        passwords.resetPassword(token, "long enough now");
    }

    @Test
    void changingAPasswordNeedsTheCurrentOne() {
        account("change@example.com");
        assertThrows(InvalidSignUpException.class,
                () -> passwords.changePassword("change@example.com", "wrong password", "brand new password"));

        passwords.changePassword("change@example.com", "old password", "brand new password");

        assertEquals("change@example.com", auth.signIn(new AuthRequest("change@example.com", "brand new password")).email());
    }
}
