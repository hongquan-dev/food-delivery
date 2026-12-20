package com.fooddelivery.notification.dto;

/**
 * Number of notifications the caller can see and has not read, returned by
 * {@code GET /notification/notifications/unread-count} and {@code POST /notification/notifications/read-all}.
 *
 * @param count {@code 0} or more
 */
public record UnreadCountDto(long count) {
}
