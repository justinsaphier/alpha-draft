package com.alphadraft.skeleton.auth;

import com.alphadraft.skeleton.league.Notifier;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Forgotten passwords (an emailed one-time link) and password changes for a signed-in player. Either
// way, every sign-in token issued before the change stops working (see User.changePasswordHash).
@Service
public class PasswordService {

    static final int MIN_PASSWORD_LENGTH = 8;
    static final Duration LINK_LIFETIME = Duration.ofMinutes(30);

    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final Notifier notifier;
    private final AccountLookup accounts;
    private final Clock clock;
    private final String frontendUrl;
    private final SecureRandom random = new SecureRandom();

    public PasswordService(UserRepository users, PasswordResetTokenRepository tokens, PasswordEncoder passwordEncoder,
                           Notifier notifier, AccountLookup accounts, Clock clock,
                           @Value("${app.frontend-url:${app.cors.allowed-origin:http://localhost:5173}}") String frontendUrl) {
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.notifier = notifier;
        this.accounts = accounts;
        this.clock = clock;
        this.frontendUrl = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
    }

    // Emails a reset link if the address has an account. Says nothing either way, so the form cannot
    // be used to find out who has an account. A new link replaces any earlier one.
    @Transactional
    public void requestReset(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        users.findByEmail(email.trim().toLowerCase()).ifPresent(user -> {
            tokens.deleteByUserId(user.getId());
            String token = newToken();
            tokens.save(new PasswordResetToken(user.getId(), hash(token), clock.instant().plus(LINK_LIFETIME)));
            notifier.send(user.getEmail(), "Reset your Alpha Draft password",
                    "Someone asked to reset the password for this account. To choose a new password, open this "
                            + "link within " + LINK_LIFETIME.toMinutes() + " minutes:\n\n"
                            + frontendUrl + "/reset-password?token=" + token + "\n\n"
                            + "If it was not you, ignore this email. Your password has not changed.");
        });
    }

    // Sets a new password from a reset link. The link works once, and every session signed in before
    // the reset is signed out, in case someone else had the account.
    @Transactional
    public void resetPassword(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new InvalidResetTokenException();
        }
        PasswordResetToken stored = tokens.findByTokenHash(hash(token.trim()))
                .orElseThrow(InvalidResetTokenException::new);
        if (!clock.instant().isBefore(stored.getExpiresAt())) {
            tokens.delete(stored);
            throw new InvalidResetTokenException();
        }
        requireStrongEnough(newPassword);
        User user = users.findById(stored.getUserId()).orElseThrow(InvalidResetTokenException::new);
        setPassword(user, newPassword);
        tokens.deleteByUserId(user.getId());
    }

    // A signed-in player changes their password; the current one must be right. Their other sessions
    // are signed out. The caller gives this session a fresh token (see ProfileController).
    @Transactional
    public User changePassword(String email, String currentPassword, String newPassword) {
        User user = users.findByEmail(email).orElseThrow(InvalidCredentialsException::new);
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new InvalidSignUpException(Map.of("currentPassword", "Your current password is incorrect."));
        }
        requireStrongEnough(newPassword);
        return setPassword(user, newPassword);
    }

    private User setPassword(User user, String newPassword) {
        user.changePasswordHash(passwordEncoder.encode(newPassword), clock.instant());
        User saved = users.save(user);
        accounts.forget(saved.getEmail());
        return saved;
    }

    private static void requireStrongEnough(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new InvalidSignUpException(
                    Map.of("password", "Password must be at least " + MIN_PASSWORD_LENGTH + " characters."));
        }
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
