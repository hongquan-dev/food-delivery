package com.fooddelivery.notification.event;

/**
 * Spring application event published by {@code NotificationService} inside the transaction that changed what a user
 * has read (one notification read or unread, or all read), only when something really changed. A listener that sends
 * it outside the database, e.g. to the user's other browser tabs over WebSocket, must use
 * {@code @TransactionalEventListener(phase = AFTER_COMMIT)}.
 *
 * @param userId {@code users.id} of the user whose read state changed
 */
public record ReadStateChanged(long userId) {
}
