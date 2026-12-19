package com.alphadraft.skeleton.auth;

import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_NAME_LENGTH = 40;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokens) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
    }

    public AuthResponse signUp(AuthRequest request) {
        Map<String, String> errors = validateSignUp(request);
        if (!errors.isEmpty()) {
            throw new InvalidSignUpException(errors);
        }
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        User user = new User(email, passwordEncoder.encode(request.password()), Role.PLAYER);
        if (!isBlank(request.displayName())) {
            user.updateProfile(request.displayName().trim(), null, null);
        }
        user = users.save(user);
        return respond(user);
    }

    public AuthResponse signIn(AuthRequest request) {
        if (request == null || isBlank(request.email()) || isBlank(request.password())) {
            throw new InvalidCredentialsException();
        }
        User user = users.findByEmail(normalizeEmail(request.email()))
                .filter(found -> passwordEncoder.matches(request.password(), found.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        return respond(user);
    }

    // Swaps a still-valid token for a fresh one. The account is read again, so the new token carries
    // the role as it is now. The filter has already checked the token; this checks again against the
    // database directly, so the rule holds wherever refresh is called from.
    public AuthResponse refresh(String token) {
        Claims claims;
        try {
            claims = tokens.parse(token == null ? "" : token);
        } catch (JwtException | IllegalArgumentException e) {
            throw new SessionExpiredException();
        }
        if (claims.getSubject() == null) {
            throw new SessionExpiredException();
        }
        User user = users.findByEmail(claims.getSubject()).orElseThrow(SessionExpiredException::new);
        Date issued = claims.getIssuedAt();
        if (!user.acceptsTokenIssuedAt(issued == null ? null : issued.toInstant())) {
            throw new SessionExpiredException();
        }
        return respond(user);
    }

    // A fresh token for an account, e.g. right after its password changed (which retires older tokens).
    public AuthResponse respond(User user) {
        return new AuthResponse(tokens.issue(user), user.getEmail(), user.getRole(), user.getId());
    }

    private Map<String, String> validateSignUp(AuthRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (request == null || isBlank(request.email())) {
            errors.put("email", "Email is required.");
        } else if (!normalizeEmail(request.email()).contains("@")) {
            errors.put("email", "Enter a valid email address.");
        }
        if (request == null || isBlank(request.password())) {
            errors.put("password", "Password is required.");
        } else if (request.password().length() < MIN_PASSWORD_LENGTH) {
            errors.put("password", "Password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (request != null && !isBlank(request.displayName()) && request.displayName().trim().length() > MAX_NAME_LENGTH) {
            errors.put("displayName", "Names are " + MAX_NAME_LENGTH + " characters or fewer.");
        }
        return errors;
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
