package com.fooddelivery.notification.repository;

import com.fooddelivery.notification.common.model.NotificationRead;
import com.fooddelivery.notification.common.model.NotificationReadId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Access to the {@code notification_reads} table, the read state of each user.
 */
@Repository
public interface NotificationReadRepository extends JpaRepository<NotificationRead, NotificationReadId> {
}
