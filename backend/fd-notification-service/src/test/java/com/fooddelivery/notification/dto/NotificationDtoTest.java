package com.fooddelivery.notification.dto;

import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.notification.common.model.Notification;
import com.fooddelivery.notification.common.model.NotificationType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of {@link NotificationDto#from}: the stored {@code data} text becomes a JSON object, and the read time is
 * the one given for the caller.
 */
class NotificationDtoTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-21T03:00:00Z");
    private static final Notification NOTIFICATION = new Notification(17939522308001L,
            NotificationType.RESTAURANT_SUBMITTED, UserRole.ADMIN, null,
            "{\"restaurantId\": 17939522302001, \"restaurantName\": \"Phở Hà Nội\", \"previousReviewNote\": null}",
            UUID.randomUUID(), CREATED_AT);

    @Test
    void dataBecomesAnObjectWithItsFields() {
        NotificationDto dto = NotificationDto.from(NOTIFICATION, null);

        assertThat(dto.data())
                .containsEntry("restaurantId", 17939522302001L)
                .containsEntry("restaurantName", "Phở Hà Nội")
                .containsEntry("previousReviewNote", null);
    }

    @Test
    void readAtIsTheOneOfTheCaller() {
        Instant readAt = Instant.parse("2026-12-21T04:00:00Z");

        NotificationDto dto = NotificationDto.from(NOTIFICATION, readAt);

        assertThat(dto.id()).isEqualTo(17939522308001L);
        assertThat(dto.type()).isEqualTo("RESTAURANT_SUBMITTED");
        assertThat(dto.createdAt()).isEqualTo(CREATED_AT);
        assertThat(dto.readAt()).isEqualTo(readAt);
    }
}
