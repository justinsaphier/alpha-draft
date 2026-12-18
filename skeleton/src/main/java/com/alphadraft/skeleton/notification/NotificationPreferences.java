package com.alphadraft.skeleton.notification;

import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Which league emails each player wants. Everything is on until they turn it off, on the profile page
// or with the link in an email.
@Service
public class NotificationPreferences {

    public record Preference(String type, String label, String description, boolean enabled) {
    }

    // What an unsubscribe link changed.
    public record LinkResult(String type, String label, boolean enabled) {
    }

    private final NotificationMuteRepository mutes;
    private final UserRepository users;
    private final UnsubscribeTokens tokens;

    public NotificationPreferences(NotificationMuteRepository mutes, UserRepository users, UnsubscribeTokens tokens) {
        this.mutes = mutes;
        this.users = users;
        this.tokens = tokens;
    }

    public List<Preference> of(String email) {
        long userId = user(email).getId();
        Set<String> muted = mutes.findByUserId(userId).stream().map(NotificationMute::getKind).collect(Collectors.toSet());
        return Arrays.stream(NotificationType.values())
                .map(type -> new Preference(type.name(), type.label(), type.description(), !muted.contains(type.name())))
                .toList();
    }

    // Changes only the kinds named. Throws IllegalArgumentException for a kind that does not exist.
    @Transactional
    public List<Preference> update(String email, Map<String, Boolean> changes) {
        long userId = user(email).getId();
        changes.forEach((name, enabled) -> {
            NotificationType type = NotificationType.of(name)
                    .orElseThrow(() -> new IllegalArgumentException("There is no \"" + name + "\" notification."));
            if (enabled != null) {
                set(userId, type, enabled);
            }
        });
        mutes.flush();
        return of(email);
    }

    // Follows an email's unsubscribe link (enabled = false) or undoes it. Empty when the link is not one of ours.
    @Transactional
    public Optional<LinkResult> setByLink(String token, boolean enabled) {
        return tokens.read(token).filter(claim -> users.existsById(claim.userId())).map(claim -> {
            set(claim.userId(), claim.type(), enabled);
            return new LinkResult(claim.type().name(), claim.type().label(), enabled);
        });
    }

    public boolean wants(long userId, NotificationType type) {
        return !mutes.existsByUserIdAndKind(userId, type.name());
    }

    private void set(long userId, NotificationType type, boolean enabled) {
        if (enabled) {
            mutes.deleteByUserIdAndKind(userId, type.name());
        } else if (wants(userId, type)) {
            mutes.save(new NotificationMute(userId, type));
        }
    }

    private User user(String email) {
        return users.findByEmail(email).orElseThrow(() -> new IllegalArgumentException("Your account was not found."));
    }
}
