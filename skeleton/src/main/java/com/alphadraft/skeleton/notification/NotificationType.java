package com.alphadraft.skeleton.notification;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

// The kinds of league email. Each is one switch on the profile page, on unless the player turns it off.
// Two emails of a kind to one player are at least minGap apart: a day, or an hour for trades, whose
// offers expire (see NotificationCenter, also for the one exception: turns in a slow draft). Stored by
// name, so never rename one.
public enum NotificationType {

    DRAFT("Draft day", "An hour before your draft starts, or when it starts.", "draft updates", false, false, Duration.ofDays(1)),
    YOUR_PICK("Your pick", "When you go on the clock in a draft.", "picks", true, false, Duration.ofDays(1)),
    CALLS_DUE("Calls reminder", "The day before a month starts, if you have not sent your calls.",
            "leagues waiting for your calls", false, false, Duration.ofDays(1)),
    MONTH_SCORED("Month results", "Your points and rank when a month is scored.", "month results", false, true, Duration.ofDays(1)),
    LEAGUE_WON("League wins", "When you win a league.", "league wins", true, true, Duration.ofDays(1)),
    TRADES("Trades", "Offers, answers, vetoes and waiver claims.", "trade updates", false, true, Duration.ofHours(1)),
    LEAGUE_JOINED("League requests", "When a league accepts you, or someone asks to join yours.", "league requests", false, true, Duration.ofDays(1));

    private final String label;
    private final String description;
    private final String plural;
    private final boolean immediate;
    private final boolean keeps;
    private final Duration minGap;

    NotificationType(String label, String description, String plural, boolean immediate, boolean keeps,
                     Duration minGap) {
        this.label = label;
        this.description = description;
        this.plural = plural;
        this.immediate = immediate;
        this.keeps = keeps;
        this.minGap = minGap;
    }

    public String label() { return label; }
    public String description() { return description; }

    // For a combined email, e.g. "3 trade updates".
    String plural() { return plural; }

    // Sent at once; the others wait up to a minute so that several at the same time become one email.
    boolean immediate() { return immediate; }

    // Still worth reading later, so it waits for the next email instead of being dropped when the last
    // one went out too recently.
    boolean keeps() { return keeps; }

    // The least time between two emails of this kind to one player.
    Duration minGap() { return minGap; }

    public static Optional<NotificationType> of(String name) {
        return Arrays.stream(values()).filter(type -> type.name().equals(name)).findFirst();
    }
}
