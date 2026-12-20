package com.fooddelivery.notification.repository;

import com.fooddelivery.notification.common.model.NotificationRead;
import com.fooddelivery.notification.common.model.NotificationReadId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

/**
 * Access to the {@code notification_reads} table, the read state of each user: a row means read, no row unread.
 *
 * <p>The writes report how many rows they changed, so the caller knows whether the read state really changed. They
 * run in the caller's transaction; the caller has checked that the user sees the notification.
 */
@Repository
public interface NotificationReadRepository extends JpaRepository<NotificationRead, NotificationReadId> {

    /**
     * Marks one notification read by the user, unless it already is; an existing row keeps its first read time.
     *
     * @param notificationId {@code notifications.id}
     * @param userId         {@code users.id} of the reader
     * @param readAt         when it is read
     * @return {@code 1} if it was unread, {@code 0} if it was already read
     */
    @Modifying
    @Query(value = """
            INSERT INTO notification_reads (notification_id, user_id, read_at)
            VALUES (:notificationId, :userId, :readAt)
            ON CONFLICT (notification_id, user_id) DO NOTHING""", nativeQuery = true)
    int insertIfAbsent(@Param("notificationId") long notificationId, @Param("userId") long userId,
                       @Param("readAt") Instant readAt);

    /**
     * Marks one notification unread for the user.
     *
     * @param notificationId {@code notifications.id}
     * @param userId         {@code users.id} of the reader
     * @return {@code 1} if it was read, {@code 0} if it was already unread
     */
    @Modifying
    @Query(value = "DELETE FROM notification_reads WHERE notification_id = :notificationId AND user_id = :userId",
            nativeQuery = true)
    int deleteRead(@Param("notificationId") long notificationId, @Param("userId") long userId);

    /**
     * Marks read every notification the user sees, sent to {@code role} or to the user, in one statement; the ones
     * already read keep their first read time.
     *
     * @param userId {@code users.id} of the reader
     * @param role   name of the reader's {@code UserRole}, e.g. {@code "ADMIN"}
     * @param readAt when they are read
     * @return number of notifications that were unread
     */
    @Modifying
    @Query(value = """
            INSERT INTO notification_reads (notification_id, user_id, read_at)
            SELECT n.id, :userId, :readAt FROM notifications n
            WHERE n.recipient_role = :role OR n.recipient_user_id = :userId
            ON CONFLICT (notification_id, user_id) DO NOTHING""", nativeQuery = true)
    int insertAllVisible(@Param("userId") long userId, @Param("role") String role, @Param("readAt") Instant readAt);
}
