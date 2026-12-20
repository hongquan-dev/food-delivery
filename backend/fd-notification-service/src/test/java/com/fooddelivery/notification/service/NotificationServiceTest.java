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
import com.fooddelivery.notification.dto.NotificationDto;
import com.fooddelivery.notification.dto.NotificationPage;
import com.fooddelivery.notification.event.NotificationCreated;
import com.fooddelivery.notification.event.ReadStateChanged;
import com.fooddelivery.notification.repository.NotificationReadRepository;
import com.fooddelivery.notification.repository.NotificationRepository;
import com.fooddelivery.notification.repository.ProcessedEventRepository;
import com.fooddelivery.notification.repository.VisibleNotification;
import com.fooddelivery.web.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link NotificationService}: repositories and the {@link ApplicationEventPublisher} are mocks, time
 * comes from a fixed {@link Clock}. Creation checks the saved notification, handed to the mocked {@code save}, with
 * its {@code data} JSON read back as a frontend would. Reading checks the paging, the 404 and when the read state
 * changes; which notifications a user sees is the query of {@code NotificationRepository}, checked against the
 * database by the end-to-end checklist.
 */
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00Z");
    private static final Instant SUBMITTED_AT = Instant.parse("2026-12-21T02:59:58Z");
    private static final Instant READ_AT = Instant.parse("2026-12-21T02:00:00Z");
    private static final long RESTAURANT_ID = 17939522302001L;
    private static final long OWNER_ID = 17939522301001L;
    private static final long ADMIN_ID = 17939522301002L;
    private static final long NOTIFICATION_ID = 17939522308001L;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final NotificationRepository notificationRepository = mock(NotificationRepository.class);
    private final NotificationReadRepository readRepository = mock(NotificationReadRepository.class);
    private final ProcessedEventRepository processedEventRepository = mock(ProcessedEventRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final NotificationService service = new NotificationService(notificationRepository, readRepository,
            processedEventRepository, eventPublisher, Clock.fixed(NOW, ZoneOffset.UTC));

    @Nested
    class CreateFromSubmission {

        @BeforeEach
        void eventIsNewAndSaveReturnsItsArgument() {
            when(processedEventRepository.insertIfAbsent(any(), any())).thenReturn(1);
            when(notificationRepository.save(any(Notification.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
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
            RestaurantSubmittedForReview resubmitted = RestaurantSubmittedForReview.resubmitted(RESTAURANT_ID,
                    OWNER_ID, "Phở Hà Nội", "12 Lý Thái Tổ", "+84912345678", SUBMITTED_AT, "Thiếu ảnh mặt tiền");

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
            return EventEnvelope.create(RestaurantSubmittedForReview.EVENT_TYPE,
                    RestaurantSubmittedForReview.EVENT_VERSION, "fd-restaurant-service", SUBMITTED_AT, data);
        }
    }

    @Nested
    class Paging {

        @Test
        void firstPageStartsFromTheNewestForTheCaller() {
            whenFound(rows(3));

            service.list(ADMIN_ID, UserRole.ADMIN, null, 20, false);

            verify(notificationRepository).findVisible(ADMIN_ID, UserRole.ADMIN, Long.MAX_VALUE, false, Limit.of(21));
        }

        @Test
        void cursorAndUnreadOnlyArePassedOn() {
            whenFound(List.of());

            service.list(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID, 5, true);

            verify(notificationRepository).findVisible(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID, true, Limit.of(6));
        }

        @Test
        void moreRowsThanTheSizeGiveAFullPageAndTheCursorOfItsLastItem() {
            List<VisibleNotification> rows = rows(3);
            whenFound(rows);

            NotificationPage page = service.list(ADMIN_ID, UserRole.ADMIN, null, 2, false);

            assertThat(page.items()).extracting(NotificationDto::id)
                    .containsExactly(rows.get(0).notification().getId(), rows.get(1).notification().getId());
            assertThat(page.nextCursor()).isEqualTo(rows.get(1).notification().getId());
        }

        @Test
        void lastPageHasNoCursor() {
            whenFound(rows(2));

            NotificationPage page = service.list(ADMIN_ID, UserRole.ADMIN, null, 2, false);

            assertThat(page.items()).hasSize(2);
            assertThat(page.nextCursor()).isNull();
        }

        @Test
        void noNotificationGivesAnEmptyPage() {
            whenFound(List.of());

            NotificationPage page = service.list(ADMIN_ID, UserRole.ADMIN, null, 20, false);

            assertThat(page.items()).isEmpty();
            assertThat(page.nextCursor()).isNull();
        }

        @Test
        void eachItemCarriesTheCallersReadTime() {
            whenFound(List.of(new VisibleNotification(notification(NOTIFICATION_ID), READ_AT),
                    new VisibleNotification(notification(NOTIFICATION_ID - 1000), null)));

            NotificationPage page = service.list(ADMIN_ID, UserRole.ADMIN, null, 20, false);

            assertThat(page.items()).extracting(NotificationDto::readAt).containsExactly(READ_AT, null);
        }

        private void whenFound(List<VisibleNotification> rows) {
            when(notificationRepository.findVisible(anyLong(), any(), anyLong(), anyBoolean(), any(Limit.class)))
                    .thenReturn(rows);
        }

        // count unread rows, newest first, as the query returns them
        private static List<VisibleNotification> rows(int count) {
            return LongStream.range(0, count)
                    .mapToObj(i -> new VisibleNotification(notification(NOTIFICATION_ID - i * 1000), null))
                    .toList();
        }
    }

    @Nested
    class ReadState {

        @Test
        void unreadCountIsTheCallersOwn() {
            when(notificationRepository.countUnread(ADMIN_ID, UserRole.ADMIN)).thenReturn(4L);

            assertThat(service.countUnread(ADMIN_ID, UserRole.ADMIN).count()).isEqualTo(4);
        }

        @Test
        void getReturnsTheNotificationWithoutMarkingItRead() {
            visible(null);

            NotificationDto dto = service.get(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID);

            assertThat(dto.id()).isEqualTo(NOTIFICATION_ID);
            assertThat(dto.readAt()).isNull();
            verifyNoInteractions(readRepository, eventPublisher);
        }

        @Test
        void notificationTheCallerDoesNotSeeIsNotFound() {
            when(notificationRepository.findVisibleById(NOTIFICATION_ID, ADMIN_ID, UserRole.ADMIN))
                    .thenReturn(Optional.empty());

            assertNotFound(() -> service.get(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID));
            assertNotFound(() -> service.markRead(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID));
            assertNotFound(() -> service.markUnread(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID));
            verifyNoInteractions(readRepository, eventPublisher);
        }

        @Test
        void markReadRecordsTheTimeAndTellsTheCallersOtherTabs() {
            visible(null);
            when(readRepository.insertIfAbsent(NOTIFICATION_ID, ADMIN_ID, NOW)).thenReturn(1);

            NotificationDto dto = service.markRead(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID);

            assertThat(dto.readAt()).isEqualTo(NOW);
            verify(eventPublisher).publishEvent(new ReadStateChanged(ADMIN_ID));
        }

        @Test
        void markReadTwiceKeepsTheFirstTimeAndChangesNothing() {
            visible(READ_AT);

            NotificationDto dto = service.markRead(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID);

            assertThat(dto.readAt()).isEqualTo(READ_AT);
            verify(readRepository, never()).insertIfAbsent(anyLong(), anyLong(), any());
            verifyNoInteractions(eventPublisher);
        }

        // The column keeps microseconds, so the time returned must be the one a later read gets back
        @Test
        void readTimeIsCutToTheMicrosecondsTheDatabaseKeeps() {
            Instant withNanos = Instant.parse("2026-12-21T03:00:00.123456789Z");
            Instant stored = Instant.parse("2026-12-21T03:00:00.123456Z");
            NotificationService nanoService = new NotificationService(notificationRepository, readRepository,
                    processedEventRepository, eventPublisher, Clock.fixed(withNanos, ZoneOffset.UTC));
            visible(null);
            when(readRepository.insertIfAbsent(NOTIFICATION_ID, ADMIN_ID, stored)).thenReturn(1);

            NotificationDto dto = nanoService.markRead(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID);

            assertThat(dto.readAt()).isEqualTo(stored);
            verify(readRepository).insertIfAbsent(NOTIFICATION_ID, ADMIN_ID, stored);
        }

        @Test
        void markReadThatAnotherRequestJustDidPublishesNothing() {
            visible(null);
            when(readRepository.insertIfAbsent(NOTIFICATION_ID, ADMIN_ID, NOW)).thenReturn(0);

            NotificationDto dto = service.markRead(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID);

            assertThat(dto.readAt()).isNotNull();
            verifyNoInteractions(eventPublisher);
        }

        @Test
        void markUnreadDeletesTheReadAndTellsTheCallersOtherTabs() {
            visible(READ_AT);
            when(readRepository.deleteRead(NOTIFICATION_ID, ADMIN_ID)).thenReturn(1);

            NotificationDto dto = service.markUnread(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID);

            assertThat(dto.readAt()).isNull();
            verify(readRepository).deleteRead(NOTIFICATION_ID, ADMIN_ID);
            verify(eventPublisher).publishEvent(new ReadStateChanged(ADMIN_ID));
        }

        @Test
        void markUnreadOfAnUnreadNotificationChangesNothing() {
            visible(null);

            NotificationDto dto = service.markUnread(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID);

            assertThat(dto.readAt()).isNull();
            verify(readRepository, never()).deleteRead(anyLong(), anyLong());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        void markAllReadMarksEveryVisibleNotificationAndReturnsTheCountAfterwards() {
            when(readRepository.insertAllVisible(ADMIN_ID, "ADMIN", NOW)).thenReturn(3);
            when(notificationRepository.countUnread(ADMIN_ID, UserRole.ADMIN)).thenReturn(0L);

            assertThat(service.markAllRead(ADMIN_ID, UserRole.ADMIN).count()).isZero();
            verify(eventPublisher).publishEvent(new ReadStateChanged(ADMIN_ID));
        }

        @Test
        void markAllReadWithNothingUnreadPublishesNothing() {
            when(readRepository.insertAllVisible(eq(ADMIN_ID), anyString(), any())).thenReturn(0);

            service.markAllRead(ADMIN_ID, UserRole.ADMIN);

            verifyNoInteractions(eventPublisher);
        }

        private void visible(Instant readAt) {
            when(notificationRepository.findVisibleById(NOTIFICATION_ID, ADMIN_ID, UserRole.ADMIN))
                    .thenReturn(Optional.of(new VisibleNotification(notification(NOTIFICATION_ID), readAt)));
        }

        private static void assertNotFound(Executable call) {
            BusinessException e = catchThrowableOfType(BusinessException.class, call::execute);
            assertThat(e).isNotNull();
            assertThat(e.getStatus()).isEqualTo(ApiStatus.NOT_FOUND);
            assertThat(e.getCode()).isEqualTo("NOTIFICATION_NOT_FOUND");
        }
    }

    // A notification for every admin, as createFromSubmission saves it
    private static Notification notification(long id) {
        return new Notification(id, NotificationType.RESTAURANT_SUBMITTED, UserRole.ADMIN, null,
                "{\"restaurantId\": " + RESTAURANT_ID + ", \"restaurantName\": \"Phở Hà Nội\"}", UUID.randomUUID(),
                SUBMITTED_AT);
    }
}
