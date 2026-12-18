package com.alphadraft.skeleton.league;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

// Emails about trades and waiver claims. They go out only once the change is saved, so nobody hears
// about a move that was rolled back, and a slow mail server never holds a league's rosters locked.
@Component
public class MoveNotifications {

    private final Notifier notifier;

    public MoveNotifications(Notifier notifier) {
        this.notifier = notifier;
    }

    public void send(League league, Team team, String subject, String body) {
        if (team == null || team.isBot() || team.getOwnerEmail() == null) {
            return;
        }
        String email = team.getOwnerEmail();
        String title = league.getName() + ": " + subject;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            notifier.send(email, title, body);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                notifier.send(email, title, body);
            }
        });
    }
}
