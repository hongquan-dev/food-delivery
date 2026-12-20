package com.fooddelivery.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link EventEnvelope}: the required fields its constructor checks and the {@code create} factory.
 */
class EventEnvelopeTest {

    private static final UUID ID = UUID.fromString("3f1c2a9e-8b7d-4c1e-9a55-0d6b2f4e7a10");
    private static final Instant AT = Instant.parse("2026-12-20T08:15:30.123Z");

    @Test
    void createKeepsTheFieldsAndGivesARandomEventId() {
        EventEnvelope<String> first = EventEnvelope.create("SomethingHappened", 2, "fd-x-service", AT, "data");
        EventEnvelope<String> second = EventEnvelope.create("SomethingHappened", 2, "fd-x-service", AT, "data");

        assertThat(first.eventType()).isEqualTo("SomethingHappened");
        assertThat(first.eventVersion()).isEqualTo(2);
        assertThat(first.producer()).isEqualTo("fd-x-service");
        assertThat(first.occurredAt()).isEqualTo(AT);
        assertThat(first.data()).isEqualTo("data");
        assertThat(first.eventId()).isNotNull().isNotEqualTo(second.eventId());
    }

    @Test
    void rejectsAMissingEventId() {
        assertThatThrownBy(() -> new EventEnvelope<>(null, "T", 1, AT, "p", "d"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("eventId");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void rejectsABlankEventType(String eventType) {
        assertThatThrownBy(() -> new EventEnvelope<>(ID, eventType, 1, AT, "p", "d"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("eventType");
    }

    @Test
    void rejectsANullEventType() {
        assertThatThrownBy(() -> new EventEnvelope<>(ID, null, 1, AT, "p", "d"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("eventType");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rejectsAVersionBelowOne(int version) {
        assertThatThrownBy(() -> new EventEnvelope<>(ID, "T", version, AT, "p", "d"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("eventVersion");
    }

    @Test
    void acceptsVersionOne() {
        assertThat(new EventEnvelope<>(ID, "T", 1, AT, "p", "d").eventVersion()).isEqualTo(1);
    }

    @Test
    void rejectsAMissingOccurredAt() {
        assertThatThrownBy(() -> new EventEnvelope<>(ID, "T", 1, null, "p", "d"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("occurredAt");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void rejectsABlankProducer(String producer) {
        assertThatThrownBy(() -> new EventEnvelope<>(ID, "T", 1, AT, producer, "d"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("producer");
    }

    @Test
    void rejectsMissingData() {
        assertThatThrownBy(() -> new EventEnvelope<>(ID, "T", 1, AT, "p", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("data");
    }
}
