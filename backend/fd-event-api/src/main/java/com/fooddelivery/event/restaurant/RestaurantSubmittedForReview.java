package com.fooddelivery.event.restaurant;

import java.time.Instant;

/**
 * Event of topic {@code restaurant.events.v1}, key = restaurant ID: an owner sent a restaurant to the admins for
 * review, either by creating it (first time) or by resubmitting it after a rejection. Published by
 * fd-restaurant-service, consumed by fd-notification-service to notify the admins.
 *
 * <p>The compact constructor rejects a missing required field with {@link IllegalArgumentException}, so a message
 * without one is read as an {@code InvalidEventException}. Fields added later must be optional ({@code null} in older
 * messages); existing fields are never renamed, retyped or removed (see {@code docs/kafka-conventions.md}).
 *
 * @param restaurantId       ID of the restaurant, required
 * @param ownerUserId        user ID of the owner who sent it, required
 * @param name               name of the restaurant, required
 * @param address            address of the restaurant, required
 * @param phoneNumber        phone number of the restaurant as stored, e.g. {@code "+84912345678"}, required
 * @param submittedAt        when the owner sent it, UTC, required
 * @param fromStatus         status before this submission: {@code null} when the restaurant was just created,
 *                           {@code "REJECTED"} when it is resubmitted after a rejection. A string, not an enum, so a
 *                           consumer does not fail on a status added later
 * @param previousReviewNote reason of the previous rejection, {@code null} unless resubmitted
 */
public record RestaurantSubmittedForReview(
        Long restaurantId,
        Long ownerUserId,
        String name,
        String address,
        String phoneNumber,
        Instant submittedAt,
        String fromStatus,
        String previousReviewNote) {

    // Value of eventType in the envelope and of the event-type header
    public static final String EVENT_TYPE = "RestaurantSubmittedForReview";

    // Version of this record; raise it only for a change old consumers cannot read
    public static final int EVENT_VERSION = 1;

    public RestaurantSubmittedForReview {
        require(restaurantId != null, "restaurantId");
        require(ownerUserId != null, "ownerUserId");
        require(name != null && !name.isBlank(), "name");
        require(address != null && !address.isBlank(), "address");
        require(phoneNumber != null && !phoneNumber.isBlank(), "phoneNumber");
        require(submittedAt != null, "submittedAt");
    }

    /**
     * Event of a restaurant that was just created, so never reviewed before.
     *
     * @return the event with {@code fromStatus} and {@code previousReviewNote} set to {@code null}
     */
    public static RestaurantSubmittedForReview created(long restaurantId, long ownerUserId, String name,
                                                       String address, String phoneNumber, Instant submittedAt) {
        return new RestaurantSubmittedForReview(restaurantId, ownerUserId, name, address, phoneNumber, submittedAt,
                null, null);
    }

    /**
     * Event of a rejected restaurant that its owner sent again.
     *
     * @param previousReviewNote reason the admin gave when rejecting it, {@code null} if none was stored
     * @return the event with {@code fromStatus} {@code "REJECTED"}
     */
    public static RestaurantSubmittedForReview resubmitted(long restaurantId, long ownerUserId, String name,
                                                           String address, String phoneNumber, Instant submittedAt,
                                                           String previousReviewNote) {
        return new RestaurantSubmittedForReview(restaurantId, ownerUserId, name, address, phoneNumber, submittedAt,
                "REJECTED", previousReviewNote);
    }

    // Rejects a missing required field with its name in the message
    private static void require(boolean present, String field) {
        if (!present) {
            throw new IllegalArgumentException(field + " is required");
        }
    }
}
