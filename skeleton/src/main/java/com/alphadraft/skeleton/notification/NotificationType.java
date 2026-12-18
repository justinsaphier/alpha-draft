package com.alphadraft.skeleton.notification;

import java.util.Arrays;
import java.util.Optional;

// The kinds of league email. Each is one switch on the profile page, on unless the player turns it off,
// and a player gets at most one email of each kind a day (see NotificationCenter). Stored by name, so
// never rename one.
public enum NotificationType {

    DRAFT("Draft day", "An hour before your draft starts, or when it starts.", "draft updates", false, false),
    YOUR_PICK("Your pick", "When you go on the clock in a draft.", "picks", true, false),
    CALLS_DUE("Calls reminder", "The day before a month starts, if you have not sent your calls.",
            "leagues waiting for your calls", false, false),
    MONTH_SCORED("Month results", "Your points and rank when a month is scored.", "month results", false, true),
    LEAGUE_WON("League wins", "When you win a league.", "league wins", true, true),
    TRADES("Trades", "Offers, answers, vetoes and waiver claims.", "trade updates", false, true),
    LEAGUE_JOINED("League requests", "When a league accepts you.", "leagues accepted you", false, true);

    private final String label;
    private final String description;
    private final String plural;
    private final boolean immediate;
    private final boolean keeps;

    NotificationType(String label, String description, String plural, boolean immediate, boolean keeps) {
        this.label = label;
        this.description = description;
        this.plural = plural;
        this.immediate = immediate;
        this.keeps = keeps;
    }

    public String label() { return label; }
    public String description() { return description; }

    // For a combined email, e.g. "3 trade updates".
    String plural() { return plural; }

    // Sent at once; the others wait up to a minute so that several at the same time become one email.
    boolean immediate() { return immediate; }

    // Still worth reading a day later, so it waits for the next email instead of being dropped when
    // today's has already gone.
    boolean keeps() { return keeps; }

    public static Optional<NotificationType> of(String name) {
        return Arrays.stream(values()).filter(type -> type.name().equals(name)).findFirst();
    }
}
