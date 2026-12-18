package com.alphadraft.skeleton.notification;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// A player's email switches (/profile/notifications, signed in), and the unsubscribe link at the foot of
// every league email. The link's endpoints are under /auth, which needs no sign-in: the signed token in
// the link is the permission, and only for that one switch.
@RestController
public class NotificationController {

    public record View(List<NotificationPreferences.Preference> preferences) {
    }

    // { "preferences": { "TRADES": false } }: only the kinds named are changed.
    public record Changes(Map<String, Boolean> preferences) {
    }

    private final NotificationPreferences preferences;

    public NotificationController(NotificationPreferences preferences) {
        this.preferences = preferences;
    }

    @GetMapping("/profile/notifications")
    public View own(Principal principal) {
        return new View(preferences.of(principal.getName()));
    }

    @PutMapping("/profile/notifications")
    public View update(Principal principal, @RequestBody Changes changes) {
        Map<String, Boolean> wanted = changes == null || changes.preferences() == null ? Map.of() : changes.preferences();
        return new View(preferences.update(principal.getName(), wanted));
    }

    // A POST, so a mail scanner that opens every link cannot unsubscribe anyone. Mail apps also POST
    // here for their own "Unsubscribe" button (RFC 8058).
    @PostMapping("/auth/unsubscribe")
    public ResponseEntity<?> unsubscribe(@RequestParam(required = false) String token) {
        return byLink(token, false);
    }

    @PostMapping("/auth/resubscribe")
    public ResponseEntity<?> resubscribe(@RequestParam(required = false) String token) {
        return byLink(token, true);
    }

    private ResponseEntity<?> byLink(String token, boolean enabled) {
        var result = preferences.setByLink(token, enabled);
        if (result.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message",
                    "This unsubscribe link is not complete. Sign in and change your emails on your profile instead."));
        }
        return ResponseEntity.ok(result.get());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handle(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }
}
