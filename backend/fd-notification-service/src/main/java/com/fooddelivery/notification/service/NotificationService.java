package com.fooddelivery.notification.service;

import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.event.EventEnvelope;
import com.fooddelivery.event.InvalidEventException;
import com.fooddelivery.event.restaurant.RestaurantSubmittedForReview;
import com.fooddelivery.id.entity.EntityType;
import com.fooddelivery.id.entity.IdUtils;
import com.fooddelivery.notification.common.model.Notification;
import com.fooddelivery.notification.common.model.NotificationType;
import com.fooddelivery.notification.common.model.RestaurantNotificationData;
import com.fooddelivery.notification.dto.NotificationDto;
import com.fooddelivery.notification.dto.NotificationPage;
import com.fooddelivery.notification.dto.UnreadCountDto;
import com.fooddelivery.notification.event.NotificationCreated;
import com.fooddelivery.notification.event.ReadStateChanged;
import com.fooddelivery.notification.repository.NotificationReadRepository;
import com.fooddelivery.notification.repository.NotificationRepository;
import com.fooddelivery.notification.repository.ProcessedEventRepository;
import com.fooddelivery.notification.repository.VisibleNotification;
import com.fooddelivery.web.exception.BusinessException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * Notifications of this service: creates them from the events of other services, and serves them to the users who
 * receive them through the APIs of {@code NotificationController}.
 *
 * <p>Creation is called by the Kafka listeners with an event already parsed and knows nothing of Kafka itself. Each
 * event is handled in one transaction that records its {@code eventId} in {@code processed_events} and saves what it
 * creates, so an event delivered twice (redelivery after a crash, offset reset) creates nothing the second time.
 *
 * <p>The reading side takes the caller from the gateway's headers. A user sees a notification sent to their role or
 * to them; any other notification answers 404 {@code NOTIFICATION_NOT_FOUND}, as if it did not exist. The read state
 * is the caller's own: one admin reading a notification sent to every admin leaves it unread for the others.
 */
@Service
public class NotificationService {
    private static final Logger log = LogManager.getLogger(NotificationService.class);

    // fromStatus of a resubmission; null means the first submission
    static final String RESUBMITTED_FROM = "REJECTED";

    private static final JsonMapper DATA_JSON = JsonMapper.builder().build();

    private final NotificationRepository notificationRepository;
    private final NotificationReadRepository readRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository, NotificationReadRepository readRepository,
                               ProcessedEventRepository processedEventRepository,
                               ApplicationEventPublisher eventPublisher, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.readRepository = readRepository;
        this.processedEventRepository = processedEventRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Tells every admin that a restaurant waits for review: one notification with {@code recipient_role = ADMIN},
     * {@code RESTAURANT_SUBMITTED} for a new restaurant ({@code fromStatus} {@code null}) or
     * {@code RESTAURANT_RESUBMITTED} after a rejection ({@code fromStatus} {@code "REJECTED"}), with the restaurant
     * as {@link RestaurantNotificationData}. Publishes {@link NotificationCreated} in the transaction.
     *
     * <p>Throws {@code InvalidEventException} for any other {@code fromStatus}, which the contract does not allow;
     * nothing is saved then.
     *
     * @param event the event as read by {@code EventJson}
     * @return the new notification, or empty if this event was already handled
     */
    @Transactional
    public Optional<Notification> createFromSubmission(EventEnvelope<RestaurantSubmittedForReview> event) {
        RestaurantSubmittedForReview submission = event.data();
        NotificationType type = typeOf(submission.fromStatus());
        Instant now = now();

        if (processedEventRepository.insertIfAbsent(event.eventId(), now) == 0) {
            log.info("[NOTIFICATION] Event {} was already handled, nothing created", event.eventId());
            return Optional.empty();
        }

        RestaurantNotificationData data = new RestaurantNotificationData(submission.restaurantId(),
                submission.ownerUserId(), submission.name(), submission.address(), submission.phoneNumber(),
                submission.submittedAt(), submission.previousReviewNote());
        Notification notification = notificationRepository.save(new Notification(
                IdUtils.generate(EntityType.NOTIFICATION), type, UserRole.ADMIN, null,
                DATA_JSON.writeValueAsString(data), event.eventId(), now));
        eventPublisher.publishEvent(new NotificationCreated(notification));

        log.info("[NOTIFICATION] Created {} {} for {} | restaurantId={}", type, notification.getId(), UserRole.ADMIN,
                submission.restaurantId());
        return Optional.of(notification);
    }

    /**
     * One page of the notifications the caller sees, newest first, each with the caller's read time.
     *
     * @param userId     user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param role       role of the caller, from {@code X-User-Role}
     * @param before     only notifications with a smaller ID, i.e. the {@code nextCursor} of the previous page;
     *                   {@code null} for the first page
     * @param size       items per page, 1 to {@link NotificationPage#MAX_SIZE}, checked by {@code NotificationValidator}
     * @param unreadOnly {@code true} to leave out the notifications the caller has read
     * @return the page, with {@code nextCursor} {@code null} when no older notification is left
     */
    @Transactional(readOnly = true)
    public NotificationPage list(long userId, UserRole role, Long before, int size, boolean unreadOnly) {
        // One row more than asked tells whether another page exists, without a count query
        List<VisibleNotification> rows = notificationRepository.findVisible(userId, role,
                before == null ? Long.MAX_VALUE : before, unreadOnly, Limit.of(size + 1));
        boolean hasMore = rows.size() > size;
        List<NotificationDto> items = rows.stream().limit(size).map(NotificationService::toDto).toList();
        Long nextCursor = hasMore ? items.getLast().id() : null;
        return new NotificationPage(items, nextCursor);
    }

    /**
     * Number of notifications the caller sees and has not read.
     *
     * @param userId user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param role   role of the caller, from {@code X-User-Role}
     * @return the count
     */
    @Transactional(readOnly = true)
    public UnreadCountDto countUnread(long userId, UserRole role) {
        return new UnreadCountDto(notificationRepository.countUnread(userId, role));
    }

    /**
     * One notification with the caller's read time. Reading it this way does not mark it read.
     *
     * <p>Throws {@code BusinessException} 404 {@code NOTIFICATION_NOT_FOUND} if no notification has this ID or the
     * caller does not see it.
     *
     * @param userId         user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param role           role of the caller, from {@code X-User-Role}
     * @param notificationId ID from the path
     * @return the notification
     */
    @Transactional(readOnly = true)
    public NotificationDto get(long userId, UserRole role, long notificationId) {
        return toDto(findVisible(userId, role, notificationId));
    }

    /**
     * Marks one notification read by the caller. Calling it again changes nothing and keeps the first read time.
     * Publishes {@link ReadStateChanged} in the transaction when the notification was unread.
     *
     * <p>Throws {@code BusinessException} 404 {@code NOTIFICATION_NOT_FOUND} as {@link #get}.
     *
     * @param userId         user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param role           role of the caller, from {@code X-User-Role}
     * @param notificationId ID from the path
     * @return the notification, with its read time
     */
    @Transactional
    public NotificationDto markRead(long userId, UserRole role, long notificationId) {
        VisibleNotification found = findVisible(userId, role, notificationId);
        if (found.readAt() != null) {
            return toDto(found);
        }

        Instant now = now();
        // 0 when another request of the same user marked it read in between: nothing changed here, and its read
        // time is close enough to now to report
        if (readRepository.insertIfAbsent(notificationId, userId, now) > 0) {
            eventPublisher.publishEvent(new ReadStateChanged(userId));
            log.info("[NOTIFICATION] User {} read {}", userId, notificationId);
        }
        return NotificationDto.from(found.notification(), now);
    }

    /**
     * Marks one notification unread for the caller, e.g. to come back to it later. Calling it on an unread
     * notification changes nothing. Publishes {@link ReadStateChanged} in the transaction when it was read.
     *
     * <p>Throws {@code BusinessException} 404 {@code NOTIFICATION_NOT_FOUND} as {@link #get}.
     *
     * @param userId         user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param role           role of the caller, from {@code X-User-Role}
     * @param notificationId ID from the path
     * @return the notification, with {@code readAt} {@code null}
     */
    @Transactional
    public NotificationDto markUnread(long userId, UserRole role, long notificationId) {
        VisibleNotification found = findVisible(userId, role, notificationId);
        if (found.readAt() != null && readRepository.deleteRead(notificationId, userId) > 0) {
            eventPublisher.publishEvent(new ReadStateChanged(userId));
            log.info("[NOTIFICATION] User {} marked {} unread", userId, notificationId);
        }
        return NotificationDto.from(found.notification(), null);
    }

    /**
     * Marks read every notification the caller sees; the ones already read keep their first read time. Publishes
     * {@link ReadStateChanged} in the transaction when at least one was unread.
     *
     * @param userId user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param role   role of the caller, from {@code X-User-Role}
     * @return the unread count afterwards, {@code 0} unless a notification arrived in between
     */
    @Transactional
    public UnreadCountDto markAllRead(long userId, UserRole role) {
        int marked = readRepository.insertAllVisible(userId, role.name(), now());
        if (marked > 0) {
            eventPublisher.publishEvent(new ReadStateChanged(userId));
            log.info("[NOTIFICATION] User {} read all, {} were unread", userId, marked);
        }
        return countUnread(userId, role);
    }

    // The notification as the caller sees it; 404 NOTIFICATION_NOT_FOUND also when it exists for someone else, so
    // the answer never tells that it exists
    private VisibleNotification findVisible(long userId, UserRole role, long notificationId) {
        return notificationRepository.findVisibleById(notificationId, userId, role)
                .orElseThrow(() -> new BusinessException(ApiStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND",
                        "Notification not found"));
    }

    // Current time cut to microseconds, the precision of TIMESTAMPTZ(6), so a time returned or published right after
    // a write equals the one read back later
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static NotificationDto toDto(VisibleNotification row) {
        return NotificationDto.from(row.notification(), row.readAt());
    }

    // null -> RESTAURANT_SUBMITTED, "REJECTED" -> RESTAURANT_RESUBMITTED; any other value breaks the contract
    private static NotificationType typeOf(String fromStatus) {
        if (fromStatus == null) {
            return NotificationType.RESTAURANT_SUBMITTED;
        }
        if (RESUBMITTED_FROM.equals(fromStatus)) {
            return NotificationType.RESTAURANT_RESUBMITTED;
        }
        throw new InvalidEventException("Unexpected fromStatus of RestaurantSubmittedForReview: " + fromStatus);
    }
}
