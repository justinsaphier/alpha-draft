package com.alphadraft.skeleton.league;

// Sends one message to one player. The code that writes messages depends on this interface, not on a
// mail server. The body is plain text; EmailTemplate describes the conventions for buttons and the
// small print. League news goes through LeagueNotifications, which respects each player's choices.
public interface Notifier {

    void send(String to, String subject, String body);

    // True while messages are only being counted (the dev seeder replaying the past), so nothing about
    // them should be stored or sent later.
    default boolean isQuiet() {
        return false;
    }
}
