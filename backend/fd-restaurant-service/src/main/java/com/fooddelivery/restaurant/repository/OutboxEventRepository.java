package com.fooddelivery.restaurant.repository;

import com.fooddelivery.restaurant.common.model.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Access to the {@code outbox_events} table. {@code RestaurantEventWriter} only inserts rows; the relay that sends
 * them to Kafka reads and marks them.
 */
@Repository
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {
}
