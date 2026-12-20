package com.fooddelivery.notification.service;

import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.event.EventEnvelope;
import com.fooddelivery.event.InvalidEventException;
import com.fooddelivery.event.restaurant.RestaurantSubmittedForReview;
import com.fooddelivery.id.entity.EntityType;
import com.fooddelivery.id.entity.IdUtils;
import com.fooddelivery.notification.common.model.Notification;
import com.fooddelivery.notification.common.model.NotificationType;
import com.fooddelivery.notification.common.model.RestaurantNotificationData;
import com.fooddelivery.notification.event.NotificationCreated;
import com.fooddelivery.notification.repository.NotificationRepository;
import com.fooddelivery.notification.repository.ProcessedEventRepository;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Creates the notifications of this service from the events of other services. Called by the Kafka listeners with
 * an event already parsed; knows nothing of Kafka itself.
 *
 * <p>Each event is handled in one transaction that records its {@code eventId} in {@code processed_events} and saves
 * what it creates, so an event delivered twice (redelivery after a crash, offset reset) creates nothing the second
 * time.
 */
@Service
public class NotificationService {
    private static final Logger log = LogManager.getLogger(NotificationService.class);

    // fromStatus of a resubmission; null means the first submission
    static final String RESUBMITTED_FROM = "REJECTED";

    private static final JsonMapper DATA_JSON = JsonMapper.builder().build();

    private final NotificationRepository notificationRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository,
                               ProcessedEventRepository processedEventRepository,
                               ApplicationEventPublisher eventPublisher, Clock clock) {
        this.notificationRepository = notificationRepository;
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
        Instant now = clock.instant();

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
