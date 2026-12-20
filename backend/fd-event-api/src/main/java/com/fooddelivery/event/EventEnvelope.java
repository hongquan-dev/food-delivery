package com.fooddelivery.event;

import java.time.Instant;
import java.util.UUID;

/**
 * JSON value of every Kafka event message: the fields every event has, around the {@code data} that is specific to
 * one event type. Written and read only with {@link EventJson}.
 *
 * <p>The compact constructor rejects missing fields with {@link IllegalArgumentException}, on both sides: the producer
 * cannot build an incomplete event, and {@link EventJson#read} turns such a message into an
 * {@link InvalidEventException}.
 *
 * @param eventId      unique per event, set when the producer writes it to its outbox; consumers drop a message whose
 *                     ID they have already processed, since delivery is at-least-once
 * @param eventType    name of the event, the {@code EVENT_TYPE} constant of its data record, e.g.
 *                     {@code "RestaurantSubmittedForReview"}; also in the {@link EventHeaders#EVENT_TYPE} header
 * @param eventVersion version of {@code data}, from 1; raised only for a change that old consumers cannot read
 * @param occurredAt   when it happened (when the outbox row was written, not when it was sent), UTC
 * @param producer     module name of the producing service, e.g. {@code "fd-restaurant-service"}
 * @param data         the event itself, e.g. a {@code RestaurantSubmittedForReview}
 * @param <T>          type of {@code data}
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        int eventVersion,
        Instant occurredAt,
        String producer,
        T data) {

    public EventEnvelope {
        require(eventId != null, "eventId");
        require(eventType != null && !eventType.isBlank(), "eventType");
        if (eventVersion < 1) {
            throw new IllegalArgumentException("eventVersion must be 1 or more: " + eventVersion);
        }
        require(occurredAt != null, "occurredAt");
        require(producer != null && !producer.isBlank(), "producer");
        require(data != null, "data");
    }

    /**
     * Envelope of a new event, with a random {@code eventId}.
     *
     * @param eventType    e.g. {@code RestaurantSubmittedForReview.EVENT_TYPE}
     * @param eventVersion e.g. {@code RestaurantSubmittedForReview.EVENT_VERSION}
     * @param producer     e.g. {@code "fd-restaurant-service"}
     * @param occurredAt   e.g. {@code Instant.now(clock)}
     * @param data         the event
     * @return the envelope
     * @throws IllegalArgumentException if a field is missing, as for the constructor
     */
    public static <T> EventEnvelope<T> create(String eventType, int eventVersion, String producer, Instant occurredAt,
                                              T data) {
        return new EventEnvelope<>(UUID.randomUUID(), eventType, eventVersion, occurredAt, producer, data);
    }

    // Rejects a missing required field with its name in the message
    private static void require(boolean present, String field) {
        if (!present) {
            throw new IllegalArgumentException(field + " is required");
        }
    }
}
