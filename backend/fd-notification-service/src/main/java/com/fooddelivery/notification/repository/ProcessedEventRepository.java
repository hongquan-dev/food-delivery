package com.fooddelivery.notification.repository;

import com.fooddelivery.notification.common.model.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/**
 * Access to the {@code processed_events} table, the Kafka events already handled.
 */
@Repository
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {
}
