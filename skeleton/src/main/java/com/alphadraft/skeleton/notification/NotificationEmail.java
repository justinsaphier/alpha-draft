package com.alphadraft.skeleton.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

// One piece of league news for one player: waiting (sentAt null) or already emailed. Kept in the
// database so the one-email-a-day rule and "already reminded" survive a restart. Old rows are deleted.
@Entity
@Table(name = "notification_emails", indexes = {
    @Index(name = "idx_notification_emails_user", columnList = "userId, kind"),
    @Index(name = "idx_notification_emails_sent", columnList = "sentAt")
})
public class NotificationEmail {

    static final int MAX_SUBJECT = 200;
    static final int MAX_BODY = 2000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false)
    private long userId;

    // A NotificationType name (a plain string for the reason given in NotificationMute).
    @Column(nullable = false, length = 40)
    private String kind;

    @Column(nullable = false, length = MAX_SUBJECT)
    private String subject;

    @Column(nullable = false, length = MAX_BODY)
    private String body;

    // Set on reminders, e.g. "calls:12:3", so a job that runs every few minutes reminds only once.
    @Column(length = 100)
    private String onceKey;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant sentAt;

    protected NotificationEmail() {
    }

    public NotificationEmail(long userId, NotificationType type, String subject, String body, String onceKey,
                             Instant createdAt) {
        this.userId = userId;
        this.kind = type.name();
        this.subject = cut(subject, MAX_SUBJECT);
        this.body = cut(body, MAX_BODY);
        this.onceKey = onceKey;
        this.createdAt = createdAt;
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    public void markSent(Instant at) {
        this.sentAt = at;
    }

    public long getId() { return id; }
    public long getUserId() { return userId; }
    public String getKind() { return kind; }
    public String getSubject() { return subject; }
    public String getBody() { return body; }
    public String getOnceKey() { return onceKey; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }
}
