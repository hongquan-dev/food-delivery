package com.fooddelivery.event;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

/**
 * The one JSON writer and reader of the Kafka events, used by producers (outbox payload) and consumers (message
 * value), so both sides apply the same rules:
 *
 * <ul>
 *   <li>Times ({@code Instant}) are ISO-8601 strings in UTC, e.g. {@code "2026-12-20T08:15:30.123Z"}.</li>
 *   <li>Unknown fields are ignored, so a producer can add a field before its consumers know it.</li>
 *   <li>{@code null} fields are written as {@code null}, not left out.</li>
 * </ul>
 *
 * <p>Uses its own mapper, not the one of the Spring context, so a service's Jackson settings cannot change the
 * contract. Thread-safe.
 */
public final class EventJson {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private EventJson() {
    }

    /**
     * Writes an envelope as the JSON value of a message.
     *
     * @param envelope the event, complete since its constructor checked it
     * @return the JSON, e.g. {@code {"eventId":"3f1c...","eventType":"RestaurantSubmittedForReview",...}}
     */
    public static String write(EventEnvelope<?> envelope) {
        return MAPPER.writeValueAsString(envelope);
    }

    /**
     * Reads the JSON value of a message as an event of the expected type.
     *
     * @param json              message value
     * @param expectedEventType {@code eventType} the message must have, e.g.
     *                          {@code RestaurantSubmittedForReview.EVENT_TYPE}
     * @param dataType          record of {@code data}, e.g. {@code RestaurantSubmittedForReview.class}
     * @return the envelope with {@code data} as {@code dataType}
     * @throws InvalidEventException if {@code json} is {@code null}, blank or not JSON, a required field of the envelope
     *                               or of {@code data} is missing or has the wrong type, or {@code eventType} is not
     *                               {@code expectedEventType}
     */
    public static <T> EventEnvelope<T> read(String json, String expectedEventType, Class<T> dataType) {
        if (json == null || json.isBlank()) {
            throw new InvalidEventException("Event value is empty");
        }

        JavaType type = MAPPER.getTypeFactory().constructParametricType(EventEnvelope.class, dataType);
        EventEnvelope<T> envelope;
        try {
            envelope = MAPPER.readValue(json, type);
        } catch (JacksonException e) {
            // Also covers a missing required field: the record constructors throw IllegalArgumentException, which
            // Jackson wraps
            throw new InvalidEventException("Event is not a valid " + expectedEventType + ": " + e.getOriginalMessage(),
                    e);
        }

        if (envelope == null) {
            throw new InvalidEventException("Event value is JSON null");
        }
        if (!envelope.eventType().equals(expectedEventType)) {
            throw new InvalidEventException(
                    "Expected event type " + expectedEventType + " but got " + envelope.eventType());
        }
        return envelope;
    }
}
