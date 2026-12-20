package com.fooddelivery.notification.service;

import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.event.EventEnvelope;
import com.fooddelivery.event.InvalidEventException;
import com.fooddelivery.event.restaurant.RestaurantSubmittedForReview;
import com.fooddelivery.id.entity.EntityType;
import com.fooddelivery.id.entity.IdUtils;
import com.fooddelivery.notification.common.model.Notification;
import com.fooddelivery.notification.common.model.NotificationType;
import com.fooddelivery.notification.event.NotificationCreated;
import com.fooddelivery.notification.repository.NotificationRepository;
import com.fooddelivery.notification.repository.ProcessedEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link NotificationService}: repositories and the {@link ApplicationEventPublisher} are mocks, the
 * saved notification is the object handed to the mocked {@code save}, time comes from a fixed {@link Clock}. The
 * {@code data} JSON is read back as a frontend would.
 */
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00Z");
    private static final Instant SUBMITTED_AT = Instant.parse("2026-12-21T02:59:58Z");
    private static final long RESTAURANT_ID = 17939522302001L;
    private static final long OWNER_ID = 17939522301001L;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final NotificationRepository notificationRepository = mock(NotificationRepository.class);
    private final ProcessedEventRepository processedEventRepository = mock(ProcessedEventRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final NotificationService service = new NotificationService(notificationRepository,
            processedEventRepository, eventPublisher, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void eventIsNewAndSaveReturnsItsArgument() {
        when(processedEventRepository.insertIfAbsent(any(), any())).thenReturn(1);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void firstSubmissionTellsEveryAdminThatARestaurantWasSubmitted() {
        EventEnvelope<RestaurantSubmittedForReview> event = event(created());

        Notification notification = service.createFromSubmission(event).orElseThrow();

        assertThat(notification.getType()).isEqualTo(NotificationType.RESTAURANT_SUBMITTED);
        assertThat(notification.getRecipientRole()).isEqualTo(UserRole.ADMIN);
        assertThat(notification.getRecipientUserId()).isNull();
        assertThat(notification.getSourceEventId()).isEqualTo(event.eventId());
        assertThat(notification.getCreatedAt()).isEqualTo(NOW);
        assertThat(IdUtils.decodeObjectType(notification.getId())).isEqualTo(EntityType.NOTIFICATION);
        verify(notificationRepository).save(notification);
    }

    @Test
    void dataHoldsTheRestaurantAsSubmitted() {
        Notification notification = service.createFromSubmission(event(created())).orElseThrow();

        JsonNode data = JSON.readTree(notification.getData());
        assertThat(data.get("restaurantId").asLong()).isEqualTo(RESTAURANT_ID);
        assertThat(data.get("ownerUserId").asLong()).isEqualTo(OWNER_ID);
        assertThat(data.get("restaurantName").asString()).isEqualTo("Phở Hà Nội");
        assertThat(data.get("address").asString()).isEqualTo("12 Lý Thái Tổ");
        assertThat(data.get("phoneNumber").asString()).isEqualTo("+84912345678");
        assertThat(data.get("submittedAt").asString()).isEqualTo("2026-12-21T02:59:58Z");
        assertThat(data.get("previousReviewNote").isNull()).isTrue();
    }

    @Test
    void resubmissionAfterARejectionCarriesThePreviousReason() {
        RestaurantSubmittedForReview resubmitted = RestaurantSubmittedForReview.resubmitted(RESTAURANT_ID, OWNER_ID,
                "Phở Hà Nội", "12 Lý Thái Tổ", "+84912345678", SUBMITTED_AT, "Thiếu ảnh mặt tiền");

        Notification notification = service.createFromSubmission(event(resubmitted)).orElseThrow();

        assertThat(notification.getType()).isEqualTo(NotificationType.RESTAURANT_RESUBMITTED);
        assertThat(JSON.readTree(notification.getData()).get("previousReviewNote").asString())
                .isEqualTo("Thiếu ảnh mặt tiền");
    }

    @Test
    void eventIsRecordedAsProcessedAtTheCurrentTime() {
        EventEnvelope<RestaurantSubmittedForReview> event = event(created());

        service.createFromSubmission(event);

        verify(processedEventRepository).insertIfAbsent(event.eventId(), NOW);
    }

    @Test
    void newNotificationIsPublishedForTheListenersAfterCommit() {
        Notification notification = service.createFromSubmission(event(created())).orElseThrow();

        verify(eventPublisher).publishEvent(new NotificationCreated(notification));
    }

    @Test
    void eventAlreadyHandledCreatesNothing() {
        when(processedEventRepository.insertIfAbsent(any(), any())).thenReturn(0);

        Optional<Notification> result = service.createFromSubmission(event(created()));

        assertThat(result).isEmpty();
        verify(notificationRepository, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void fromStatusOutsideTheContractIsAnInvalidEvent() {
        RestaurantSubmittedForReview odd = new RestaurantSubmittedForReview(RESTAURANT_ID, OWNER_ID, "Phở Hà Nội",
                "12 Lý Thái Tổ", "+84912345678", SUBMITTED_AT, "SUSPENDED", null);

        assertThatThrownBy(() -> service.createFromSubmission(event(odd)))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("SUSPENDED");
        verifyNoInteractions(processedEventRepository, eventPublisher);
        verify(notificationRepository, never()).save(any());
    }

    private static RestaurantSubmittedForReview created() {
        return RestaurantSubmittedForReview.created(RESTAURANT_ID, OWNER_ID, "Phở Hà Nội", "12 Lý Thái Tổ",
                "+84912345678", SUBMITTED_AT);
    }

    private static EventEnvelope<RestaurantSubmittedForReview> event(RestaurantSubmittedForReview data) {
        return EventEnvelope.create(RestaurantSubmittedForReview.EVENT_TYPE, RestaurantSubmittedForReview.EVENT_VERSION,
                "fd-restaurant-service", SUBMITTED_AT, data);
    }
}
