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
    static final Duration LINK_LIFETIME = Duration.ofHours(1);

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
    // be used to find out who has an account. Links already sent keep working until one is used or they run
    // out: emails can arrive late or out of order, and the first one opened should work.
    @Transactional
    public void requestReset(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        users.findByEmail(email.trim().toLowerCase()).ifPresent(user -> {
            tokens.deleteByUserIdAndExpiresAtBefore(user.getId(), clock.instant());
            String token = newToken();
            tokens.save(new PasswordResetToken(user.getId(), hash(token), clock.instant().plus(LINK_LIFETIME)));
            notifier.send(user.getEmail(), "Reset your Alpha Draft password",
                    "Someone asked to reset the password for this Alpha Draft account (" + user.getEmail() + "). "
                            + "If it was you, choose a new one here:\n\n"
                            + "Choose a new password: " + frontendUrl + "/reset-password?token=" + token + "\n\n"
                            + "The link works once, for the next hour. Setting a new password signs out your other devices.\n\n"
                            + "If it was not you, ignore this email. Your password has not changed.");
        });
    }

    // The account a reset link is for, while the link still works. Lets the reset page say "this link has
    // expired" before the player types a new password.
    @Transactional(readOnly = true)
    public User accountFor(String token) {
        return users.findById(liveToken(token).getUserId()).orElseThrow(InvalidResetTokenException::new);
    }

    // Sets a new password from a reset link. The link works once, and every session signed in before
    // the reset is signed out, in case someone else had the account. Returns the account, so the caller
    // can sign the player in with a fresh token.
    @Transactional
    public User resetPassword(String token, String newPassword) {
        PasswordResetToken stored = liveToken(token);
        requireStrongEnough(newPassword);
        User user = users.findById(stored.getUserId()).orElseThrow(InvalidResetTokenException::new);
        User saved = setPassword(user, newPassword);
        tokens.deleteByUserId(user.getId());
        return saved;
    }

    private PasswordResetToken liveToken(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidResetTokenException();
        }
        return tokens.findByTokenHash(hash(token.trim()))
                .filter(stored -> clock.instant().isBefore(stored.getExpiresAt()))
                .orElseThrow(InvalidResetTokenException::new);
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
