package com.fooddelivery.notification.event;

import com.fooddelivery.dto.requestid.RequestIds;
import com.fooddelivery.event.EventEnvelope;
import com.fooddelivery.event.EventJson;
import com.fooddelivery.event.InvalidEventException;
import com.fooddelivery.event.restaurant.RestaurantSubmittedForReview;
import com.fooddelivery.notification.service.NotificationService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.logging.log4j.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Unit tests of {@link RestaurantEventListener}: records are built by hand as the Kafka consumer would hand them over,
 * with their headers, and {@link NotificationService} is a mock.
 */
class RestaurantEventListenerTest {

    private static final String TOPIC = "restaurant.events.v1";
    private static final String TYPE = RestaurantSubmittedForReview.EVENT_TYPE;
    private static final Instant SUBMITTED_AT = Instant.parse("2026-12-21T02:59:58Z");
    private static final RestaurantSubmittedForReview DATA = RestaurantSubmittedForReview.created(17939522302001L,
            17939522301001L, "Phở Hà Nội", "12 Lý Thái Tổ", "+84912345678", SUBMITTED_AT);

    private final NotificationService notificationService = mock(NotificationService.class);
    private final RestaurantEventListener listener = new RestaurantEventListener(notificationService);

    @AfterEach
    void clearThreadContext() {
        ThreadContext.clearMap();
    }

    @Test
    void submissionIsParsedAndHandedToTheService() {
        EventEnvelope<RestaurantSubmittedForReview> event = envelope(TYPE, 1);

        listener.onRestaurantEvent(record(EventJson.write(event), TYPE, "req-1"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<EventEnvelope<RestaurantSubmittedForReview>> captor =
                ArgumentCaptor.forClass(EventEnvelope.class);
        verify(notificationService).createFromSubmission(captor.capture());
        assertThat(captor.getValue()).isEqualTo(event);
    }

    @Test
    void eventTypeNotUsedByThisServiceIsSkipped() {
        listener.onRestaurantEvent(record("{\"anything\":true}", "RestaurantApproved", "req-1"));

        verifyNoInteractions(notificationService);
    }

    @Test
    void missingEventTypeHeaderIsAnInvalidEvent() {
        String json = EventJson.write(envelope(TYPE, 1));

        assertThatThrownBy(() -> listener.onRestaurantEvent(record(json, null, "req-1")))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("event-type");
        verifyNoInteractions(notificationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "{\"eventType\":\"RestaurantSubmittedForReview\"}", ""})
    void unreadableValueIsAnInvalidEvent(String value) {
        assertThatThrownBy(() -> listener.onRestaurantEvent(record(value, TYPE, "req-1")))
                .isInstanceOf(InvalidEventException.class);
        verifyNoInteractions(notificationService);
    }

    @Test
    void bodyOfAnotherTypeThanItsHeaderIsAnInvalidEvent() {
        String json = EventJson.write(envelope("RestaurantApproved", 1));

        assertThatThrownBy(() -> listener.onRestaurantEvent(record(json, TYPE, "req-1")))
                .isInstanceOf(InvalidEventException.class);
        verifyNoInteractions(notificationService);
    }

    @Test
    void unknownEventVersionIsAnInvalidEvent() {
        String json = EventJson.write(envelope(TYPE, 2));

        assertThatThrownBy(() -> listener.onRestaurantEvent(record(json, TYPE, "req-1")))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("eventVersion 2");
        verifyNoInteractions(notificationService);
    }

    @Test
    void requestIdOfTheEventIsInTheThreadContextWhileTheServiceRunsOnly() {
        List<String> seen = new ArrayList<>();
        doAnswer(invocation -> {
            seen.add(ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY));
            return Optional.empty();
        }).when(notificationService).createFromSubmission(any());

        listener.onRestaurantEvent(record(EventJson.write(envelope(TYPE, 1)), TYPE, "req-1"));

        assertThat(seen).containsExactly("req-1");
        assertThat(ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY)).isNull();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"bad id!", ""})
    void missingOrInvalidRequestIdIsReplacedByANewOne(String requestId) {
        List<String> seen = new ArrayList<>();
        doAnswer(invocation -> {
            seen.add(ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY));
            return Optional.empty();
        }).when(notificationService).createFromSubmission(any());

        listener.onRestaurantEvent(record(EventJson.write(envelope(TYPE, 1)), TYPE, requestId));

        assertThat(seen).hasSize(1);
        assertThat(seen.getFirst()).isNotEqualTo(requestId).matches(RequestIds::isValid);
    }

    @Test
    void failureOfTheServiceReachesTheErrorHandlerAndClearsTheRequestId() {
        doThrow(new IllegalStateException("database down")).when(notificationService).createFromSubmission(any());

        assertThatThrownBy(() -> listener.onRestaurantEvent(record(EventJson.write(envelope(TYPE, 1)), TYPE,
                "req-1"))).isInstanceOf(IllegalStateException.class);
        assertThat(ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY)).isNull();
    }

    private static EventEnvelope<RestaurantSubmittedForReview> envelope(String eventType, int version) {
        return EventEnvelope.create(eventType, version, "fd-restaurant-service", SUBMITTED_AT, DATA);
    }

    // Record at restaurant.events.v1-1@42; a null header is left out
    private static ConsumerRecord<String, String> record(String value, String eventType, String requestId) {
        ConsumerRecord<String, String> record = new ConsumerRecord<>(TOPIC, 1, 42L, "17939522302001", value);
        if (eventType != null) {
            record.headers().add("event-type", eventType.getBytes(StandardCharsets.UTF_8));
        }
        if (requestId != null) {
            record.headers().add("x-request-id", requestId.getBytes(StandardCharsets.UTF_8));
        }
        return record;
    }
}
