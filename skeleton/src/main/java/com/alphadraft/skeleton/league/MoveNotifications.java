package com.alphadraft.skeleton.league;

import org.springframework.stereotype.Component;

// Emails about trades and waiver claims. They go through LeagueNotifications like all league news, so
// they respect each player's choices and go out only once the change is saved.
@Component
public class MoveNotifications {

    private final LeagueNotifications notifications;

    public MoveNotifications(LeagueNotifications notifications) {
        this.notifications = notifications;
    }

    public void send(League league, Team team, String subject, String body) {
        if (team != null) {
            notifications.rosterMove(team, league.getName() + ": " + subject, body);
        }
    }
}
