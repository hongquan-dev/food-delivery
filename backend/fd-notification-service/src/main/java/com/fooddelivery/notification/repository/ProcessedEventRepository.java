package com.fooddelivery.notification.repository;

import com.fooddelivery.notification.common.model.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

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

    /**
     * Deletes at most {@code batchSize} events handled before {@code cutoff}, in its own transaction. Safe once the
     * topic no longer keeps them, since a deleted event could otherwise be handled again.
     *
     * @param cutoff    an event handled before it is deleted
     * @param batchSize maximum number of rows deleted by this call
     * @return number of rows deleted, {@code 0} when none is left
     */
    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM processed_events WHERE event_id IN (
                SELECT event_id FROM processed_events WHERE processed_at < :cutoff LIMIT :batchSize)""",
            nativeQuery = true)
    int deleteProcessedBefore(@Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}
