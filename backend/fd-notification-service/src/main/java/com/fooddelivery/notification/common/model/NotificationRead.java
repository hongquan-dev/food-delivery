package com.fooddelivery.notification.common.model;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * The fact that one user has read one {@link Notification}, stored in the {@code notification_reads} table (created
 * by {@code V1__create_notifications.sql}, checked by Hibernate with {@code ddl-auto=validate}).
 *
 * <p>A row means read, no row means unread, so marking a notification unread deletes the row. Kept per user, so one
 * admin reading a notification sent to every admin leaves it unread for the others. The database deletes the rows of
 * a notification together with it ({@code ON DELETE CASCADE}).
 */
@Entity
@Table(name = "notification_reads")
public class NotificationRead {

    @EmbeddedId
    private NotificationReadId id;

    @Column(name = "read_at", nullable = false)
    private Instant readAt;

    public NotificationRead() {}

    public NotificationRead(NotificationReadId id, Instant readAt) {
        this.id = id;
        this.readAt = readAt;
    }

    public NotificationReadId getId() { return id; }

    public Instant getReadAt() { return readAt; }
}
