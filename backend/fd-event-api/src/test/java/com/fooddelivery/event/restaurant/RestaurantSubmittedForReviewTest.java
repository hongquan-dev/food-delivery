package com.fooddelivery.event.restaurant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link RestaurantSubmittedForReview}: the two factories and the required fields.
 */
class RestaurantSubmittedForReviewTest {

    private static final Instant AT = Instant.parse("2026-12-20T08:15:30.100Z");

    @Test
    void createdHasNoPreviousStatusOrNote() {
        RestaurantSubmittedForReview event = RestaurantSubmittedForReview.created(
                17939522302001L, 17939522301001L, "Phở Hà Nội", "12 Lý Thái Tổ", "+84912345678", AT);

        assertThat(event.restaurantId()).isEqualTo(17939522302001L);
        assertThat(event.ownerUserId()).isEqualTo(17939522301001L);
        assertThat(event.submittedAt()).isEqualTo(AT);
        assertThat(event.fromStatus()).isNull();
        assertThat(event.previousReviewNote()).isNull();
    }

    @Test
    void resubmittedComesFromRejectedWithTheNote() {
        RestaurantSubmittedForReview event = RestaurantSubmittedForReview.resubmitted(
                17939522302001L, 17939522301001L, "Phở Hà Nội", "12 Lý Thái Tổ", "+84912345678", AT,
                "Thiếu ảnh mặt tiền");

        assertThat(event.fromStatus()).isEqualTo("REJECTED");
        assertThat(event.previousReviewNote()).isEqualTo("Thiếu ảnh mặt tiền");
    }

    @Test
    void resubmittedAcceptsAMissingNote() {
        RestaurantSubmittedForReview event = RestaurantSubmittedForReview.resubmitted(
                1L, 2L, "Phở", "12 Lý Thái Tổ", "+84912345678", AT, null);

        assertThat(event.fromStatus()).isEqualTo("REJECTED");
        assertThat(event.previousReviewNote()).isNull();
    }

    @Test
    void rejectsAMissingRestaurantId() {
        assertThatThrownBy(() -> new RestaurantSubmittedForReview(
                null, 2L, "Phở", "12 Lý Thái Tổ", "+84912345678", AT, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("restaurantId");
    }

    @Test
    void rejectsAMissingOwnerUserId() {
        assertThatThrownBy(() -> new RestaurantSubmittedForReview(
                1L, null, "Phở", "12 Lý Thái Tổ", "+84912345678", AT, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ownerUserId");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void rejectsABlankName(String name) {
        assertThatThrownBy(() -> new RestaurantSubmittedForReview(
                1L, 2L, name, "12 Lý Thái Tổ", "+84912345678", AT, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("name");
    }

    @Test
    void rejectsAMissingAddress() {
        assertThatThrownBy(() -> new RestaurantSubmittedForReview(
                1L, 2L, "Phở", null, "+84912345678", AT, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("address");
    }

    @Test
    void rejectsAMissingPhoneNumber() {
        assertThatThrownBy(() -> new RestaurantSubmittedForReview(
                1L, 2L, "Phở", "12 Lý Thái Tổ", null, AT, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("phoneNumber");
    }

    @Test
    void rejectsAMissingSubmittedAt() {
        assertThatThrownBy(() -> new RestaurantSubmittedForReview(
                1L, 2L, "Phở", "12 Lý Thái Tổ", "+84912345678", null, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("submittedAt");
    }
}
