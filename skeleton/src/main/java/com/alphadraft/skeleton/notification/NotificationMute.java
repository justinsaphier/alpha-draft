package com.alphadraft.skeleton.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// One kind of email one player turned off. No row means on, so every account, old or new, starts with
// everything on, and a new kind needs no change to the table.
@Entity
@Table(name = "notification_mutes", uniqueConstraints = @UniqueConstraint(columnNames = {"userId", "kind"}))
public class NotificationMute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false)
    private long userId;

    // A NotificationType name. A plain string: for an enum Hibernate would add a check constraint that
    // lists today's values, and ddl-auto=update never changes it when a new one is added.
    @Column(nullable = false, length = 40)
    private String kind;

    protected NotificationMute() {
    }

    public NotificationMute(long userId, NotificationType type) {
        this.userId = userId;
        this.kind = type.name();
    }

    public long getUserId() { return userId; }
    public String getKind() { return kind; }
}
