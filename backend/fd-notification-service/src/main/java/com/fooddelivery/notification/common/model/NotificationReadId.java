package com.fooddelivery.notification.common.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;

/**
 * Key of a {@link NotificationRead}: the primary key {@code (notification_id, user_id)} of
 * {@code notification_reads}.
 *
 * @param notificationId {@code notifications.id} of the notification read
 * @param userId         {@code users.id} in auth-service of the reader
 */
@Embeddable
public record NotificationReadId(
        @Column(name = "notification_id", nullable = false, updatable = false) Long notificationId,
        @Column(name = "user_id", nullable = false, updatable = false) Long userId) implements Serializable {
}
