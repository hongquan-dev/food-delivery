package com.fooddelivery.notification.common.model;

import java.time.Instant;

/**
 * The {@code data} of a {@code RESTAURANT_SUBMITTED} or {@code RESTAURANT_RESUBMITTED} notification, stored as JSON
 * in {@code notifications.data} and returned to the frontend as it is, which writes the text from it. Only fields may
 * be added: notifications already stored keep their JSON.
 *
 * @param restaurantId       ID of the restaurant in restaurant-service, e.g. to open its review page
 * @param ownerUserId        {@code users.id} in auth-service of the owner who submitted it
 * @param restaurantName     name of the restaurant at submission
 * @param address            address of the restaurant at submission
 * @param phoneNumber        phone number as {@code +84xxxxxxxxx}
 * @param submittedAt        when the owner submitted it, in UTC
 * @param previousReviewNote reason of the rejection it answers; {@code null} for {@code RESTAURANT_SUBMITTED}
 */
public record RestaurantNotificationData(Long restaurantId, Long ownerUserId, String restaurantName, String address,
                                         String phoneNumber, Instant submittedAt, String previousReviewNote) {
}
