package com.alphadraft.skeleton.dev;

import com.alphadraft.skeleton.notification.NotificationMuteRepository;
import com.alphadraft.skeleton.notification.NotificationPreferences;
import com.alphadraft.skeleton.notification.NotificationType;
import com.alphadraft.skeleton.repository.UserRepository;
import java.util.Map;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// Gives two demo players their own email choices, so the switches on the profile page are not all the
// same: Alex skips league requests, Blake only wants to hear about trades and results. Runs after
// DemoDataSeeder has made the accounts (Spring Boot accepts traffic just after the "application ready"
// event that seeder waits for), and only while nobody has chosen anything yet.
@Component
@Profile("dev")
public class DemoNotificationSeeder {

    private final NotificationPreferences preferences;
    private final NotificationMuteRepository mutes;
    private final UserRepository users;

    public DemoNotificationSeeder(NotificationPreferences preferences, NotificationMuteRepository mutes, UserRepository users) {
        this.preferences = preferences;
        this.mutes = mutes;
        this.users = users;
    }

    @EventListener
    public void onAcceptingTraffic(AvailabilityChangeEvent<ReadinessState> event) {
        if (event.getState() != ReadinessState.ACCEPTING_TRAFFIC || mutes.count() > 0 || users.findByEmail(DemoCast.BLAKE.email()).isEmpty()) {
            return;
        }
        preferences.update(DemoCast.ALEX.email(), Map.of(NotificationType.LEAGUE_JOINED.name(), false));
        preferences.update(DemoCast.BLAKE.email(), Map.of(NotificationType.DRAFT.name(), false,
                NotificationType.YOUR_PICK.name(), false, NotificationType.CALLS_DUE.name(), false,
                NotificationType.LEAGUE_JOINED.name(), false));
    }
}
