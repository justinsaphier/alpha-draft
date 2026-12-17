package com.alphadraft.skeleton.profile;

import com.alphadraft.skeleton.auth.AuthResponse;
import com.alphadraft.skeleton.auth.AuthService;
import com.alphadraft.skeleton.auth.InvalidSignUpException;
import com.alphadraft.skeleton.auth.PasswordService;
import com.alphadraft.skeleton.model.User;
import java.util.HashMap;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// The signed-in player's own profile (/profile), other players' profiles (/users/{id}), and the
// trophy table (/trophies). Any signed-in user.
@RestController
public class ProfileController {

    public record ProfileBody(String displayName, String bio, String credentials) {
    }

    public record PasswordBody(String currentPassword, String newPassword) {
    }

    private final ProfileService profiles;
    private final PasswordService passwords;
    private final AuthService auth;

    public ProfileController(ProfileService profiles, PasswordService passwords, AuthService auth) {
        this.profiles = profiles;
        this.passwords = passwords;
        this.auth = auth;
    }

    @GetMapping("/profile")
    public ProfileService.ProfileView own(Principal principal) {
        return profiles.own(principal.getName());
    }

    @PutMapping("/profile")
    public ProfileService.ProfileView update(Principal principal, @RequestBody ProfileBody body) {
        return profiles.update(principal.getName(), body.displayName(), body.bio(), body.credentials());
    }

    // A password change signs out every earlier session, this one included, so the answer carries a
    // fresh token in the sign-in shape: { token, email, role, userId }. The app stores it in place of the old one.
    @PutMapping("/profile/password")
    public ResponseEntity<AuthResponse> changePassword(Principal principal, @RequestBody PasswordBody body) {
        User user = passwords.changePassword(principal.getName(), body == null ? null : body.currentPassword(),
                body == null ? null : body.newPassword());
        return ResponseEntity.ok(auth.respond(user));
    }

    @GetMapping("/users/{id}")
    public ProfileService.ProfileView player(@PathVariable long id) {
        return profiles.publicProfile(id);
    }

    @GetMapping("/trophies")
    public List<ProfileService.TrophyTableRow> trophies() {
        return profiles.trophyTable();
    }

    // A wrong current password or a too-short new one: the first problem as the message, plus every field.
    @ExceptionHandler(InvalidSignUpException.class)
    public ResponseEntity<Map<String, Object>> handlePassword(InvalidSignUpException e) {
        Map<String, Object> body = new HashMap<>();
        body.put("message", e.getErrors().values().iterator().next());
        body.put("errors", e.getErrors());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(ProfileException.class)
    public ResponseEntity<Map<String, String>> handle(ProfileException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
    }
}
