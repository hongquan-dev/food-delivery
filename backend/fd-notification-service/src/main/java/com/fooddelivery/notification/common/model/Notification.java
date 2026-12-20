package com.fooddelivery.notification.common.model;

import com.fooddelivery.dto.auth.UserRole;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * One notification, stored in the {@code notifications} table (created by {@code V1__create_notifications.sql},
 * checked by Hibernate with {@code ddl-auto=validate}).
 *
 * <p>Sent either to every user of a role ({@code recipientRole}, e.g. all admins) or to one user
 * ({@code recipientUserId}); exactly one of the two is set, which the database also checks. Who has read it is kept
 * per user in {@link NotificationRead}. Never updated once created.
 *
 * <p>The ID has no generated value: the caller assigns it with {@code IdUtils.generate(EntityType.NOTIFICATION)}, so
 * IDs grow with the creation time.
 */
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 50, updatable = false)
    private NotificationType type;

    // Every user of this role receives it; null when it is sent to recipientUserId
    @Enumerated(EnumType.STRING)
    @Column(name = "recipient_role", length = 32, updatable = false)
    private UserRole recipientRole;

    // users.id in auth-service of the only recipient; null when it is sent to recipientRole
    @Column(name = "recipient_user_id", updatable = false)
    private Long recipientUserId;

    // JSON object the frontend writes the text from, its fields depend on type (see NotificationType)
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "data", nullable = false, updatable = false)
    private String data;

    // eventId of the Kafka event it was created from, null if it did not come from an event
    @Column(name = "source_event_id", updatable = false)
    private UUID sourceEventId;

    // When this service created it, i.e. received the event, not when the thing it reports happened
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Notification() {}

    public Notification(Long id, NotificationType type, UserRole recipientRole, Long recipientUserId, String data,
                        UUID sourceEventId, Instant createdAt) {
        this.id = id;
        this.type = type;
        this.recipientRole = recipientRole;
        this.recipientUserId = recipientUserId;
        this.data = data;
        this.sourceEventId = sourceEventId;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }

    public NotificationType getType() { return type; }

    public UserRole getRecipientRole() { return recipientRole; }

    public Long getRecipientUserId() { return recipientUserId; }

    public String getData() { return data; }

    public UUID getSourceEventId() { return sourceEventId; }

    public Instant getCreatedAt() { return createdAt; }
}
