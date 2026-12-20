package com.fooddelivery.restaurant.common.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of the marks {@code OutboxRelay} puts on an {@link OutboxEvent}: {@link OutboxEvent#markPublished} and
 * {@link OutboxEvent#recordFailure}, on a row built in memory.
 */
class OutboxEventTest {

    private static final Instant CREATED = Instant.parse("2026-12-21T03:00:00Z");

    @Test
    void newRowIsUnsentWithoutFailures() {
        OutboxEvent row = row();

        assertThat(row.getPublishedAt()).isNull();
        assertThat(row.getAttempts()).isZero();
        assertThat(row.getLastError()).isNull();
    }

    @Test
    void failureIsCountedWithItsError() {
        OutboxEvent row = row();

        row.recordFailure("TimeoutException: Topic not present in metadata");
        row.recordFailure("KafkaException: Send failed");

        assertThat(row.getAttempts()).isEqualTo(2);
        assertThat(row.getLastError()).isEqualTo("KafkaException: Send failed");
        assertThat(row.getPublishedAt()).isNull();
    }

    @Test
    void errorIsCutToTheLengthOfTheColumn() {
        OutboxEvent row = row();

        row.recordFailure("x".repeat(OutboxEvent.MAX_ERROR_LENGTH + 1));

        assertThat(row.getLastError()).hasSize(OutboxEvent.MAX_ERROR_LENGTH);
    }

    @Test
    void errorOfExactlyTheColumnLengthIsKeptWhole() {
        OutboxEvent row = row();
        String error = "x".repeat(OutboxEvent.MAX_ERROR_LENGTH);

        row.recordFailure(error);

        assertThat(row.getLastError()).isEqualTo(error);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void missingErrorIsStoredAsUnknown(String error) {
        OutboxEvent row = row();

        row.recordFailure(error);

        assertThat(row.getAttempts()).isEqualTo(1);
        assertThat(row.getLastError()).isEqualTo("unknown error");
    }

    @Test
    void publishingKeepsTheEarlierFailures() {
        OutboxEvent row = row();
        row.recordFailure("KafkaException: Send failed");
        Instant publishedAt = CREATED.plusSeconds(30);

        row.markPublished(publishedAt);

        assertThat(row.getPublishedAt()).isEqualTo(publishedAt);
        assertThat(row.getAttempts()).isEqualTo(1);
        assertThat(row.getLastError()).isEqualTo("KafkaException: Send failed");
    }

    private static OutboxEvent row() {
        return new OutboxEvent(UUID.randomUUID(), 17939522302001L, "RestaurantSubmittedForReview",
                "restaurant.events.v1", "17939522302001", "{}", "{\"event-type\":\"RestaurantSubmittedForReview\"}",
                CREATED);
    }
}
