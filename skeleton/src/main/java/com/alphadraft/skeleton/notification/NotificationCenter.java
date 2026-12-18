package com.alphadraft.skeleton.notification;

import com.alphadraft.skeleton.league.Notifier;
import com.alphadraft.skeleton.mail.EmailTemplate;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

// Turns league news into email without flooding anyone. News is written down first; then, for each
// player and kind:
//   - kinds the player turned off are skipped;
//   - news that arrives together (two leagues scored the same evening) goes out as one email;
//   - at most one email of each kind a day. Later news waits for the next day's email if it keeps
//     (results, trades), and is dropped if it does not (a pick that is long over).
// Every email ends with a link that turns that kind off. A failure here is logged and never breaks the
// league action behind it.
@Service
public class NotificationCenter {

    private static final Logger log = LoggerFactory.getLogger(NotificationCenter.class);
    private static final Duration ONE_DAY = Duration.ofHours(24);
    private static final Duration KEEP_ROWS = Duration.ofDays(60);

    private final Notifier notifier;
    private final NotificationEmailRepository emails;
    private final NotificationPreferences preferences;
    private final UnsubscribeTokens tokens;
    private final UserRepository users;
    private final Clock clock;
    private final TransactionTemplate ownTransaction;
    private final Duration settle;
    private final String frontendUrl;

    // settleSeconds: how long news waits for company, so one job that covers several leagues makes one email.
    public NotificationCenter(Notifier notifier, NotificationEmailRepository emails, NotificationPreferences preferences,
                              UnsubscribeTokens tokens, UserRepository users, Clock clock,
                              PlatformTransactionManager transactions,
                              @Value("${app.notifications.settle-seconds:15}") long settleSeconds,
                              @Value("${app.frontend-url:${app.cors.allowed-origin:http://localhost:5173}}") String frontendUrl) {
        this.notifier = notifier;
        this.emails = emails;
        this.preferences = preferences;
        this.tokens = tokens;
        this.users = users;
        this.clock = clock;
        this.settle = Duration.ofSeconds(settleSeconds);
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        this.ownTransaction = new TransactionTemplate(transactions);
        this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // The address of a page in the app, for links in the message.
    public String link(String path) {
        return frontendUrl + path;
    }

    // onceKey, when given, makes this a one-time message: a second one with the same key is ignored.
    public void tell(String email, NotificationType type, String subject, String body, String onceKey) {
        if (email == null) {
            return;
        }
        if (notifier.isQuiet()) {
            notifier.send(email, subject, body); // Only counted: the demo seeder is replaying the past.
            return;
        }
        // After the commit, and in a transaction of its own: news about something rolled back is never
        // sent, and a problem here cannot undo the league action.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    record(email, type, subject, body, onceKey);
                }
            });
        } else {
            record(email, type, subject, body, onceKey);
        }
    }

    private void record(String email, NotificationType type, String subject, String body, String onceKey) {
        try {
            ownTransaction.executeWithoutResult(status -> {
                User user = users.findByEmail(email.toLowerCase()).orElse(null);
                if (user == null || !preferences.wants(user.getId(), type)
                        || (onceKey != null && emails.existsByUserIdAndOnceKey(user.getId(), onceKey))) {
                    return;
                }
                emails.saveAndFlush(new NotificationEmail(user.getId(), type, subject, body, onceKey, clock.instant()));
                if (type.immediate()) {
                    deliver(user.getId(), type);
                }
            });
        } catch (RuntimeException e) {
            log.warn("A {} email could not be prepared: {}", type, e.toString());
        }
    }

    // Every minute: sends the news that has waited long enough, one email per player and kind.
    @Scheduled(initialDelayString = "${app.notifications.flush-ms:60000}", fixedDelayString = "${app.notifications.flush-ms:60000}")
    public void flush() {
        Instant settled = clock.instant().minus(settle);
        Map<String, NotificationEmail> newest = new LinkedHashMap<>();
        for (NotificationEmail waiting : emails.findBySentAtIsNullOrderByIdAsc()) {
            newest.put(waiting.getUserId() + " " + waiting.getKind(), waiting);
        }
        for (NotificationEmail last : newest.values()) {
            if (last.getCreatedAt().isAfter(settled)) {
                continue; // More may be on its way; the next run picks it up.
            }
            try {
                ownTransaction.executeWithoutResult(status -> NotificationType.of(last.getKind())
                        .ifPresentOrElse(type -> deliver(last.getUserId(), type), () -> emails.delete(last)));
            } catch (RuntimeException e) {
                log.warn("A {} email could not be sent: {}", last.getKind(), e.toString());
            }
        }
    }

    @Scheduled(cron = "${app.notifications.cleanup-cron:0 30 12 * * *}", zone = "America/New_York")
    public void deleteOldRows() {
        ownTransaction.executeWithoutResult(status -> emails.deleteByCreatedAtBefore(clock.instant().minus(KEEP_ROWS)));
    }

    private void deliver(long userId, NotificationType type) {
        List<NotificationEmail> waiting = emails.findByUserIdAndKindAndSentAtIsNullOrderByIdAsc(userId, type.name());
        if (waiting.isEmpty()) {
            return;
        }
        User user = users.findById(userId).orElse(null);
        if (user == null || !preferences.wants(userId, type)) {
            emails.deleteAll(waiting);
            return;
        }
        Instant now = clock.instant();
        if (emails.existsByUserIdAndKindAndSentAtAfter(userId, type.name(), now.minus(ONE_DAY))) {
            if (!type.keeps()) {
                emails.deleteAll(waiting);
            }
            return;
        }
        waiting.forEach(news -> news.markSent(now));
        emails.saveAll(waiting);
        String subject = waiting.size() == 1 ? waiting.get(0).getSubject()
                : "Alpha Draft: " + waiting.size() + " " + type.plural();
        notifier.send(user.getEmail(), subject, body(waiting) + footer(user, type));
    }

    private static String body(List<NotificationEmail> news) {
        if (news.size() == 1) {
            return news.get(0).getBody();
        }
        StringBuilder out = new StringBuilder();
        for (NotificationEmail item : news) {
            out.append(out.isEmpty() ? "" : "\n\n").append("* ").append(item.getSubject()).append("\n\n").append(item.getBody());
        }
        return out.toString();
    }

    private String footer(User user, NotificationType type) {
        return EmailTemplate.FOOTER_MARK + "You get this because \"" + type.label() + "\" emails are on for " + user.getEmail()
                + ".\nTurn them off: " + link("/unsubscribe?token=" + tokens.issue(user.getId(), type))
                + "\nChoose what you get: " + link("/profile#notifications");
    }
}
