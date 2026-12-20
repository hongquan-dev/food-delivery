package com.fooddelivery.notification.common.model;

/**
 * Kind of a {@link Notification}, stored by name in {@code notifications.type}. The backend stores only the kind and
 * its {@code data}; the frontend writes the text shown for each kind.
 *
 * <p>A new kind needs a new migration that replaces the {@code ck_notifications_type} constraint.
 */
public enum NotificationType {
    // To admins: an owner created a restaurant, which waits for review. data: the restaurant from the event
    RESTAURANT_SUBMITTED,
    // To admins: an owner resubmitted a rejected restaurant. data: the restaurant and the previous rejection reason
    RESTAURANT_RESUBMITTED
}
