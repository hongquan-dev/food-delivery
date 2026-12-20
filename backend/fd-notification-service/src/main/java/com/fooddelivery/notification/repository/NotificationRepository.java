package com.fooddelivery.notification.repository;

import com.fooddelivery.notification.common.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Access to the {@code notifications} table.
 */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {
}
