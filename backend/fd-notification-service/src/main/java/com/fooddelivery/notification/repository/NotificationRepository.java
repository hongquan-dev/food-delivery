package com.fooddelivery.notification.repository;

import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.notification.common.model.Notification;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Access to the {@code notifications} table.
 *
 * <p>A user sees a notification sent to their role ({@code recipient_role}) or to them ({@code recipient_user_id});
 * the queries that read for one user apply this rule and join that user's {@code notification_reads} row, so a
 * notification of another user is never returned, not even as "not found".
 */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /**
     * Notifications the user sees with an ID below {@code before}, newest first, with the user's read time.
     *
     * @param userId     {@code users.id} of the reader
     * @param role       role of the reader
     * @param before     only IDs strictly below it; {@code Long.MAX_VALUE} for the first page
     * @param unreadOnly {@code true} to leave out the notifications the user has read
     * @param limit      rows returned at most
     * @return the rows, empty if none
     */
    @Query("""
            SELECT new com.fooddelivery.notification.repository.VisibleNotification(n, r.readAt)
            FROM Notification n
            LEFT JOIN NotificationRead r ON r.id.notificationId = n.id AND r.id.userId = :userId
            WHERE (n.recipientRole = :role OR n.recipientUserId = :userId)
              AND n.id < :before
              AND (:unreadOnly = FALSE OR r.readAt IS NULL)
            ORDER BY n.id DESC""")
    List<VisibleNotification> findVisible(@Param("userId") long userId, @Param("role") UserRole role,
                                          @Param("before") long before, @Param("unreadOnly") boolean unreadOnly,
                                          Limit limit);

    /**
     * One notification with the user's read time, if the user sees it.
     *
     * @param id     {@code notifications.id}
     * @param userId {@code users.id} of the reader
     * @param role   role of the reader
     * @return the row, or empty if no notification has this ID or the user does not see it
     */
    @Query("""
            SELECT new com.fooddelivery.notification.repository.VisibleNotification(n, r.readAt)
            FROM Notification n
            LEFT JOIN NotificationRead r ON r.id.notificationId = n.id AND r.id.userId = :userId
            WHERE n.id = :id AND (n.recipientRole = :role OR n.recipientUserId = :userId)""")
    Optional<VisibleNotification> findVisibleById(@Param("id") long id, @Param("userId") long userId,
                                                  @Param("role") UserRole role);

    /**
     * Number of notifications the user sees and has not read.
     *
     * @param userId {@code users.id} of the reader
     * @param role   role of the reader
     * @return {@code 0} or more
     */
    @Query("""
            SELECT COUNT(n) FROM Notification n
            WHERE (n.recipientRole = :role OR n.recipientUserId = :userId)
              AND NOT EXISTS (SELECT 1 FROM NotificationRead r
                              WHERE r.id.notificationId = n.id AND r.id.userId = :userId)""")
    long countUnread(@Param("userId") long userId, @Param("role") UserRole role);

    /**
     * Deletes at most {@code batchSize} notifications created before {@code cutoff}, in its own transaction; the
     * database deletes their {@code notification_reads} rows with them ({@code ON DELETE CASCADE}).
     *
     * @param cutoff    a notification created before it is deleted
     * @param batchSize maximum number of notifications deleted by this call
     * @return number of notifications deleted, {@code 0} when none is left
     */
    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM notifications WHERE id IN (
                SELECT id FROM notifications WHERE created_at < :cutoff LIMIT :batchSize)""", nativeQuery = true)
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}
