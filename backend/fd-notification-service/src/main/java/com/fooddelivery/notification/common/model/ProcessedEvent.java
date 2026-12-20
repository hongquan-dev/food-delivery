package com.fooddelivery.notification.common.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * A Kafka event this service has already handled, stored in the {@code processed_events} table (created by
 * {@code V1__create_notifications.sql}, checked by Hibernate with {@code ddl-auto=validate}).
 *
 * <p>Written in the same transaction as the notifications the event creates. Kafka may deliver an event twice
 * (redelivery after a crash, offset reset), and the second time this row already exists, so nothing is created again.
 * Rows are deleted at the same age as the notifications.
 */
@Entity
@Table(name = "processed_events")
public class ProcessedEvent {

    // eventId of the event envelope
    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    public ProcessedEvent() {}

    public ProcessedEvent(UUID eventId, Instant processedAt) {
        this.eventId = eventId;
        this.processedAt = processedAt;
    }

    public UUID getEventId() { return eventId; }

    public Instant getProcessedAt() { return processedAt; }
}
