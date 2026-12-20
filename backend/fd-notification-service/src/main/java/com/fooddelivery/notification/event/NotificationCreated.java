package com.fooddelivery.notification.event;

import com.fooddelivery.notification.common.model.Notification;

/**
 * Spring application event published by {@code NotificationService} inside the transaction that saved a new
 * notification. A listener that sends it outside the database, e.g. over WebSocket, must use
 * {@code @TransactionalEventListener(phase = AFTER_COMMIT)}, so nothing is sent for a rolled-back notification.
 *
 * @param notification the saved notification
 */
public record NotificationCreated(Notification notification) {
}
