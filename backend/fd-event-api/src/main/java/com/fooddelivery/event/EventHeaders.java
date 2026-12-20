package com.fooddelivery.event;

/**
 * Names of the Kafka headers every event message carries, part of the contract: the producer's outbox writes them,
 * consumers read them. Values are UTF-8 strings.
 */
public final class EventHeaders {

    // Same value as eventType in the envelope, e.g. "RestaurantSubmittedForReview", so a consumer can skip a type it
    // does not handle without parsing the JSON
    public static final String EVENT_TYPE = "event-type";

    // ID of the request that caused the event, e.g. "3f2a9c1e-7b4d-4e0a-9f1c-2d6e8b5a7c30", so the log lines of the
    // gateway, the producer and the consumers share it. Absent if the event did not come from a request. Same name as
    // the gRPC metadata and, in lowercase, the HTTP header of the gateway (RequestIds of common-dto-lib)
    public static final String REQUEST_ID = "x-request-id";

    private EventHeaders() {
    }
}
