package com.fooddelivery.notification.repository;

import com.fooddelivery.notification.common.model.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

/**
 * Access to the {@code processed_events} table, the Kafka events already handled.
 */
@Repository
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {

    /**
     * Records that the event is being handled, unless it already was. Must run inside the transaction that writes
     * what the event creates, so both are committed together or not at all.
     *
     * <p>{@code ON CONFLICT DO NOTHING} instead of a read then an insert: a second delivery of the same event waits
     * for the first transaction and then inserts nothing, without a unique constraint error.
     *
     * @param eventId     {@code eventId} of the event envelope
     * @param processedAt when it is handled
     * @return {@code 1} if this call recorded the event, {@code 0} if it was already recorded (a duplicate)
     */
    @Modifying
    @Query(value = """
            INSERT INTO processed_events (event_id, processed_at) VALUES (:eventId, :processedAt)
            ON CONFLICT (event_id) DO NOTHING""", nativeQuery = true)
    int insertIfAbsent(@Param("eventId") UUID eventId, @Param("processedAt") Instant processedAt);
}
