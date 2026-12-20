package com.fooddelivery.notification.repository;

import com.fooddelivery.notification.common.model.Notification;

import java.time.Instant;

/**
 * Row of the queries of {@link NotificationRepository} that read notifications for one user: a notification that
 * user can see, with that user's read time.
 *
 * @param notification the notification
 * @param readAt       when that user read it; {@code null} if unread
 */
public record VisibleNotification(Notification notification, Instant readAt) {
}
