package com.fooddelivery.notification.dto;

import com.fooddelivery.notification.common.model.Notification;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;

/**
 * Notification returned by the APIs instead of the {@link Notification} entity, as one user sees it: with that user's
 * own read time, never another user's. The frontend writes the text from {@code type} and {@code data}.
 *
 * @param id        14-digit ID from {@code IdUtils}, e.g. {@code 17939522308001}; newer notifications have larger IDs
 * @param type      name of a {@code NotificationType}, e.g. {@code RESTAURANT_SUBMITTED}
 * @param data      JSON object whose fields depend on {@code type}, e.g. a {@code RestaurantNotificationData}
 * @param createdAt when this service created it, UTC
 * @param readAt    when the caller read it, UTC; {@code null} if the caller has not read it
 */
public record NotificationDto(Long id, String type, Map<String, Object> data, Instant createdAt, Instant readAt) {

    private static final JsonMapper DATA_JSON = JsonMapper.builder().build();
    private static final TypeReference<Map<String, Object>> DATA_TYPE = new TypeReference<>() {};

    // The notification with readAt of one user, null if unread. data is parsed from the stored JSON text
    public static NotificationDto from(Notification notification, Instant readAt) {
        return new NotificationDto(notification.getId(), notification.getType().name(),
                DATA_JSON.readValue(notification.getData(), DATA_TYPE), notification.getCreatedAt(), readAt);
    }
}
