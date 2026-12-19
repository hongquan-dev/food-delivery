package com.fooddelivery.restaurant.common.model;

/**
 * Step of the review of a {@link Restaurant}, stored by name in {@code restaurant_reviews.action} (limited by the
 * {@code ck_restaurant_reviews_action} constraint, so a new value needs a migration).
 */
public enum ReviewAction {
    // The owner sent the restaurant for review: at creation (from no status) or after a rejection (REJECTED -> PENDING)
    SUBMITTED,
    // An admin accepted it: PENDING -> ACTIVE
    APPROVED,
    // An admin refused it with a reason: PENDING -> REJECTED
    REJECTED,
    // An admin hid it from customers with a reason: ACTIVE -> SUSPENDED
    SUSPENDED,
    // An admin opened it again: SUSPENDED -> ACTIVE
    REACTIVATED
}
