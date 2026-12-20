package com.fooddelivery.notification.dto;

import java.util.List;

/**
 * One page of {@code GET /notification/notifications}, newest first. The next page is asked with
 * {@code ?before=<nextCursor>}, which returns the notifications older than the last one of this page.
 *
 * @param items      at most the requested size, newest first; empty if none
 * @param nextCursor ID of the last item when older notifications remain; {@code null} on the last page
 */
public record NotificationPage(List<NotificationDto> items, Long nextCursor) {

    // Page size when ?size= is absent
    public static final int DEFAULT_SIZE = 20;

    // Largest ?size= accepted, so one request never reads the whole table
    public static final int MAX_SIZE = 50;
}
