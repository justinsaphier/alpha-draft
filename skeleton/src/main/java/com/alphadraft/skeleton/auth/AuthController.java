package com.alphadraft.skeleton.auth;

import com.alphadraft.skeleton.model.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    public record ForgotPasswordRequest(String email) {
    }

    public record ResetPasswordRequest(String token, String password) {
    }

    public record ResetLinkRequest(String token) {
    }

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthService authService;
    private final PasswordService passwordService;
    private final PasswordResetRequests resetRequests;

    public AuthController(AuthService authService, PasswordService passwordService, PasswordResetRequests resetRequests) {
        this.authService = authService;
        this.passwordService = passwordService;
        this.resetRequests = resetRequests;
    }

    @PostMapping("/signup")
    public ResponseEntity<AuthResponse> signUp(@RequestBody AuthRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.signUp(request));
    }

    @PostMapping("/signin")
    public ResponseEntity<AuthResponse> signIn(@RequestBody AuthRequest request) {
        return ResponseEntity.ok(authService.signIn(request));
    }

    // Same body as sign-in, with a new token. SecurityConfig lets only signed-in requests reach this,
    // so a missing, invalid or expired token is already a 401.
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        String token = authorization != null && authorization.startsWith(BEARER_PREFIX)
                ? authorization.substring(BEARER_PREFIX.length()).trim() : null;
        return ResponseEntity.ok(authService.refresh(token));
    }

    // Always 202 with the same words, whether or not the email has an account and even when too many
    // links were asked for (see PasswordResetRequests).
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(@RequestBody ForgotPasswordRequest body,
                                                              HttpServletRequest request) {
        resetRequests.request(body == null ? null : body.email(), clientAddress(request));
        return ResponseEntity.accepted().body(Map.of("message",
                "If that email has an account, a reset link is on its way. It works for one hour."));
    }

    // Whether a reset link still works, and whose it is: { email }. A POST, so the token stays out of
    // server logs. 400 for a used, expired or unknown link, as for the reset itself.
    @PostMapping("/reset-password/check")
    public ResponseEntity<Map<String, String>> checkResetLink(@RequestBody ResetLinkRequest request) {
        User user = passwordService.accountFor(request == null ? null : request.token());
        return ResponseEntity.ok(Map.of("email", user.getEmail()));
    }

    // Sets the new password and answers like a sign-in, so the player goes straight into the app.
    @PostMapping("/reset-password")
    public ResponseEntity<AuthResponse> resetPassword(@RequestBody ResetPasswordRequest request) {
        User user = passwordService.resetPassword(request == null ? null : request.token(),
                request == null ? null : request.password());
        return ResponseEntity.ok(authService.respond(user));
    }

    // The visitor's own address. Behind Render (and its Cloudflare edge) the connection itself comes from
    // a proxy, which passes the address on in a header. A visitor could fake the second header, so the
    // per-email limit is the one that counts; this one only slows down casual abuse.
    private static String clientAddress(HttpServletRequest request) {
        String edge = request.getHeader("CF-Connecting-IP");
        if (edge != null && !edge.isBlank()) {
            return edge.trim();
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return String.valueOf(request.getRemoteAddr());
    }

    @ExceptionHandler(InvalidResetTokenException.class)
    public ResponseEntity<Map<String, String>> handleInvalidResetToken(InvalidResetTokenException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }

    // Same { "errors": { field: message } } shape the stock endpoints use.
    @ExceptionHandler(InvalidSignUpException.class)
    public ResponseEntity<Map<String, Map<String, String>>> handleInvalidSignUp(InvalidSignUpException e) {
        return ResponseEntity.badRequest().body(Map.of("errors", e.getErrors()));
    }

    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    public ResponseEntity<Map<String, Map<String, String>>> handleDuplicateEmail(EmailAlreadyRegisteredException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("errors", Map.of("email", e.getMessage())));
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(InvalidCredentialsException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(SessionExpiredException.class)
    public ResponseEntity<Map<String, String>> handleSessionExpired(SessionExpiredException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
    }
}
