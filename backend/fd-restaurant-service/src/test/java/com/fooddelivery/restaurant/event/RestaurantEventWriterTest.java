package com.fooddelivery.restaurant.event;

import com.fooddelivery.dto.requestid.RequestIds;
import com.fooddelivery.event.EventEnvelope;
import com.fooddelivery.event.EventJson;
import com.fooddelivery.event.restaurant.RestaurantSubmittedForReview;
import com.fooddelivery.restaurant.common.model.OutboxEvent;
import com.fooddelivery.restaurant.common.model.Restaurant;
import com.fooddelivery.restaurant.common.model.RestaurantStatus;
import com.fooddelivery.restaurant.repository.OutboxEventRepository;
import org.apache.logging.log4j.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Unit tests of {@link RestaurantEventWriter}: the outbox row it saves (mocked repository, captured), read back with
 * {@code EventJson} as a consumer would, with a fixed {@link Clock} in Vietnam's zone and the request ID put into the
 * Log4j2 {@link ThreadContext} as the request filter does.
 */
class RestaurantEventWriterTest {

    private static final long OWNER_ID = 17939522301001L;
    private static final long RESTAURANT_ID = 17939522302001L;
    private static final Instant NOW = Instant.parse("2026-12-19T03:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final String TYPE = RestaurantSubmittedForReview.EVENT_TYPE;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final OutboxEventRepository outboxEventRepository = mock(OutboxEventRepository.class);
    private final RestaurantEventWriter writer = new RestaurantEventWriter(outboxEventRepository, CLOCK);

    @AfterEach
    void clearThreadContext() {
        ThreadContext.clearMap();
    }

    @Test
    void queuesTheEventOnTheRestaurantTopicWithTheRestaurantIdAsKey() {
        writer.restaurantCreated(restaurant());

        OutboxEvent row = savedRow();
        assertThat(row.getTopic()).isEqualTo("restaurant.events.v1");
        assertThat(row.getMessageKey()).isEqualTo("17939522302001");
        assertThat(row.getAggregateId()).isEqualTo(RESTAURANT_ID);
        assertThat(row.getEventType()).isEqualTo(TYPE);
        assertThat(row.getCreatedAt()).isEqualTo(NOW);
        assertThat(row.getPublishedAt()).isNull();
        assertThat(row.getAttempts()).isZero();
    }

    @Test
    void createdIsASubmissionWithoutPreviousStatus() {
        writer.restaurantCreated(restaurant());

        OutboxEvent row = savedRow();
        EventEnvelope<RestaurantSubmittedForReview> event = read(row);
        assertThat(event.eventId()).isEqualTo(row.getEventId());
        assertThat(event.eventVersion()).isEqualTo(1);
        assertThat(event.producer()).isEqualTo("fd-restaurant-service");
        assertThat(event.occurredAt()).isEqualTo(NOW);
        assertThat(event.data()).isEqualTo(RestaurantSubmittedForReview.created(RESTAURANT_ID, OWNER_ID, "Phở Hà Nội",
                "12 Lý Thái Tổ", "+84912345678", Instant.parse("2026-12-19T02:30:00Z")));
    }

    // The restaurant keeps local times of the clock's zone (UTC+7); the event carries the same moment in UTC
    @Test
    void submittedAtIsTheSameMomentInUtc() {
        writer.restaurantCreated(restaurant());

        assertThat(read(savedRow()).data().submittedAt()).isEqualTo(Instant.parse("2026-12-19T02:30:00Z"));
    }

    @Test
    void resubmittedComesFromRejectedWithThePreviousReason() {
        writer.restaurantResubmitted(restaurant(), "Địa chỉ không rõ");

        RestaurantSubmittedForReview data = read(savedRow()).data();
        assertThat(data.fromStatus()).isEqualTo("REJECTED");
        assertThat(data.previousReviewNote()).isEqualTo("Địa chỉ không rõ");
        assertThat(data.name()).isEqualTo("Phở Hà Nội");
    }

    @Test
    void headersCarryTheEventTypeAndTheRequestId() {
        ThreadContext.put(RequestIds.THREAD_CONTEXT_KEY, "3f2a9c1e-7b4d-4e0a-9f1c-2d6e8b5a7c30");

        writer.restaurantCreated(restaurant());

        assertThat(headers(savedRow())).containsExactly(
                Map.entry("event-type", TYPE),
                Map.entry("x-request-id", "3f2a9c1e-7b4d-4e0a-9f1c-2d6e8b5a7c30"));
    }

    // Outside a request (e.g. a scheduled job) there is no ID; an invalid one is not passed on either
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"bad id!", ""})
    void headersLeaveOutAMissingOrInvalidRequestId(String requestId) {
        if (requestId != null) {
            ThreadContext.put(RequestIds.THREAD_CONTEXT_KEY, requestId);
        }

        writer.restaurantCreated(restaurant());

        assertThat(headers(savedRow())).containsOnlyKeys("event-type");
    }

    @Test
    void eachEventGetsItsOwnEventId() {
        writer.restaurantCreated(restaurant());
        writer.restaurantResubmitted(restaurant(), "Địa chỉ không rõ");

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository, times(2)).save(captor.capture());
        List<OutboxEvent> rows = captor.getAllValues();
        assertThat(rows.get(0).getEventId()).isNotEqualTo(rows.get(1).getEventId());
    }

    private static Restaurant restaurant() {
        Restaurant restaurant = new Restaurant(RESTAURANT_ID, OWNER_ID, "Phở Hà Nội", "12 Lý Thái Tổ",
                "+84912345678", null, RestaurantStatus.PENDING);
        restaurant.setSubmittedAt(LocalDateTime.parse("2026-12-19T09:30:00"));
        return restaurant;
    }

    private OutboxEvent savedRow() {
        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(captor.capture());
        return captor.getValue();
    }

    private static EventEnvelope<RestaurantSubmittedForReview> read(OutboxEvent row) {
        return EventJson.read(row.getPayload(), TYPE, RestaurantSubmittedForReview.class);
    }

    private static Map<String, String> headers(OutboxEvent row) {
        return JSON.readValue(row.getHeaders(), new TypeReference<Map<String, String>>() {});
    }
}
