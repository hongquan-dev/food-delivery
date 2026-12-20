package com.fooddelivery.notification.websocket;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fooddelivery.notification.dto.NotificationDto;

/**
 * Message the server sends over {@code /notification/ws}, as a JSON text frame. The client never sends anything; it
 * does every action through the REST APIs. Two types:
 * <pre>
 * {"type":"NOTIFICATION_CREATED","notification":{"id":...,"type":...,"data":{...},"createdAt":...,"readAt":null}}
 * {"type":"READ_STATE_CHANGED"}
 * </pre>
 * {@code READ_STATE_CHANGED} tells a user that their read state changed in another tab, so the client reloads the
 * list and the unread count through REST.
 *
 * @param type         {@link #NOTIFICATION_CREATED} or {@link #READ_STATE_CHANGED}
 * @param notification the new notification, as the REST APIs return it; {@code null}, and left out of the JSON, for
 *                     {@code READ_STATE_CHANGED}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SocketMessage(String type, NotificationDto notification) {

    public static final String NOTIFICATION_CREATED = "NOTIFICATION_CREATED";
    public static final String READ_STATE_CHANGED = "READ_STATE_CHANGED";

    public static SocketMessage created(NotificationDto notification) {
        return new SocketMessage(NOTIFICATION_CREATED, notification);
    }

    public static SocketMessage readStateChanged() {
        return new SocketMessage(READ_STATE_CHANGED, null);
    }
}
