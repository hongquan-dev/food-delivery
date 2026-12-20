package com.fooddelivery.restaurant.repository;

import com.fooddelivery.restaurant.common.model.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Access to the {@code outbox_events} table. {@code RestaurantEventWriter} only inserts rows; {@code OutboxRelay}
 * reads, marks and deletes them.
 */
@Repository
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /**
     * Takes the PostgreSQL advisory lock {@code key} for the current transaction, without waiting. It is released
     * when the transaction ends, so it must be called inside one.
     *
     * @param key lock key, unique within the database
     * @return {@code true} if this transaction now holds the lock, {@code false} if another one holds it
     */
    @Query(value = "SELECT pg_try_advisory_xact_lock(:key)", nativeQuery = true)
    boolean tryAdvisoryXactLock(@Param("key") long key);

    /**
     * Oldest rows not sent yet, in {@code id} order, the order they must reach Kafka in. Uses the partial index
     * {@code idx_outbox_events_unpublished}.
     *
     * @param limit maximum number of rows returned
     */
    @Query(value = "SELECT * FROM outbox_events WHERE published_at IS NULL ORDER BY id LIMIT :limit",
            nativeQuery = true)
    List<OutboxEvent> findUnpublished(@Param("limit") int limit);

    /**
     * Deletes at most {@code batchSize} rows sent before {@code cutoff}, in its own transaction. Rows not sent yet
     * are never deleted, however old.
     *
     * @param cutoff    a row published before it is deleted
     * @param batchSize maximum number of rows deleted by this call
     * @return number of rows deleted, {@code 0} when none is left
     */
    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM outbox_events WHERE id IN (
                SELECT id FROM outbox_events WHERE published_at < :cutoff LIMIT :batchSize)""", nativeQuery = true)
    int deletePublishedBefore(@Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}
