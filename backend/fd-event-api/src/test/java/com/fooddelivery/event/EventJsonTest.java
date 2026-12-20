package com.fooddelivery.event;

import com.fooddelivery.event.restaurant.RestaurantSubmittedForReview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link EventJson} with {@link RestaurantSubmittedForReview} as the data: the JSON it writes, reading it
 * back, and every kind of message it must refuse with {@link InvalidEventException}.
 */
class EventJsonTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String TYPE = RestaurantSubmittedForReview.EVENT_TYPE;

    private static final EventEnvelope<RestaurantSubmittedForReview> RESUBMITTED = new EventEnvelope<>(
            UUID.fromString("3f1c2a9e-8b7d-4c1e-9a55-0d6b2f4e7a10"), TYPE, 1,
            Instant.parse("2026-12-20T08:15:30.123Z"), "fd-restaurant-service",
            RestaurantSubmittedForReview.resubmitted(17939522302001L, 17939522301001L, "Phở Hà Nội",
                    "12 Lý Thái Tổ, Hoàn Kiếm, Hà Nội", "+84912345678", Instant.parse("2026-12-20T08:15:30.100Z"),
                    "Thiếu ảnh mặt tiền"));

    // A valid message, as a producer would write it, with "%s" in place of one part the tests change
    private static final String VALID = """
            {"eventId":"3f1c2a9e-8b7d-4c1e-9a55-0d6b2f4e7a10","eventType":"RestaurantSubmittedForReview",
             "eventVersion":1,"occurredAt":"2026-12-20T08:15:30.123Z","producer":"fd-restaurant-service",
             "data":{"restaurantId":17939522302001,"ownerUserId":17939522301001,"name":"Phở Hà Nội",
                     "address":"12 Lý Thái Tổ","phoneNumber":"+84912345678",
                     "submittedAt":"2026-12-20T08:15:30.100Z","fromStatus":null,"previousReviewNote":null}}""";

    @Test
    void readsBackWhatItWrites() {
        EventEnvelope<RestaurantSubmittedForReview> read =
                EventJson.read(EventJson.write(RESUBMITTED), TYPE, RestaurantSubmittedForReview.class);

        assertThat(read).isEqualTo(RESUBMITTED);
    }

    @Test
    void writesTimesAsIsoStringsInUtc() {
        JsonNode json = JSON.readTree(EventJson.write(RESUBMITTED));

        assertThat(json.get("occurredAt").asString()).isEqualTo("2026-12-20T08:15:30.123Z");
        assertThat(json.get("data").get("submittedAt").asString()).isEqualTo("2026-12-20T08:15:30.100Z");
    }

    @Test
    void writesTheEnvelopeFieldsAndKeepsNullDataFields() {
        EventEnvelope<RestaurantSubmittedForReview> created = EventEnvelope.create(TYPE, 1, "fd-restaurant-service",
                Instant.parse("2026-12-20T08:15:30Z"), RestaurantSubmittedForReview.created(
                        1L, 2L, "Phở", "12 Lý Thái Tổ", "+84912345678", Instant.parse("2026-12-20T08:15:30Z")));

        JsonNode json = JSON.readTree(EventJson.write(created));

        assertThat(json.propertyNames())
                .containsExactlyInAnyOrder("eventId", "eventType", "eventVersion", "occurredAt", "producer", "data");
        assertThat(json.get("eventId").asString()).isEqualTo(created.eventId().toString());
        assertThat(json.get("data").has("fromStatus")).isTrue();
        assertThat(json.get("data").get("fromStatus").isNull()).isTrue();
    }

    @Test
    void readsAValidMessage() {
        EventEnvelope<RestaurantSubmittedForReview> read =
                EventJson.read(VALID, TYPE, RestaurantSubmittedForReview.class);

        assertThat(read.eventId()).isEqualTo(UUID.fromString("3f1c2a9e-8b7d-4c1e-9a55-0d6b2f4e7a10"));
        assertThat(read.occurredAt()).isEqualTo(Instant.parse("2026-12-20T08:15:30.123Z"));
        assertThat(read.data().restaurantId()).isEqualTo(17939522302001L);
        assertThat(read.data().fromStatus()).isNull();
    }

    // A producer may add fields before its consumers know them
    @Test
    void ignoresUnknownFieldsInTheEnvelopeAndInData() {
        String json = VALID
                .replace("\"producer\"", "\"traceId\":\"abc\",\"producer\"")
                .replace("\"fromStatus\"", "\"cuisine\":\"Phở\",\"fromStatus\"");

        assertThat(EventJson.read(json, TYPE, RestaurantSubmittedForReview.class).data().name())
                .isEqualTo("Phở Hà Nội");
    }

    // Messages written before an optional field existed simply do not have it
    @Test
    void readsAMissingOptionalFieldAsNull() {
        String json = VALID.replace(",\"previousReviewNote\":null", "");

        assertThat(EventJson.read(json, TYPE, RestaurantSubmittedForReview.class).data().previousReviewNote())
                .isNull();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "not json", "{\"eventId\":", "null", "[]"})
    void refusesAValueThatIsNotAnEventObject(String json) {
        assertThatThrownBy(() -> EventJson.read(json, TYPE, RestaurantSubmittedForReview.class))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void refusesAMissingEventId() {
        String json = VALID.replace("\"eventId\":\"3f1c2a9e-8b7d-4c1e-9a55-0d6b2f4e7a10\",", "");

        assertThatThrownBy(() -> EventJson.read(json, TYPE, RestaurantSubmittedForReview.class))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void refusesAnEventIdThatIsNotAUuid() {
        String json = VALID.replace("3f1c2a9e-8b7d-4c1e-9a55-0d6b2f4e7a10", "event-1");

        assertThatThrownBy(() -> EventJson.read(json, TYPE, RestaurantSubmittedForReview.class))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void refusesAMissingVersion() {
        String json = VALID.replace("\"eventVersion\":1,", "");

        assertThatThrownBy(() -> EventJson.read(json, TYPE, RestaurantSubmittedForReview.class))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void refusesAVersionThatIsNotANumber() {
        String json = VALID.replace("\"eventVersion\":1", "\"eventVersion\":\"one\"");

        assertThatThrownBy(() -> EventJson.read(json, TYPE, RestaurantSubmittedForReview.class))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void refusesAMissingRequiredDataField() {
        String json = VALID.replace("\"restaurantId\":17939522302001,", "");

        assertThatThrownBy(() -> EventJson.read(json, TYPE, RestaurantSubmittedForReview.class))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("restaurantId");
    }

    @Test
    void refusesATimeThatIsNotIso() {
        String json = VALID.replace("2026-12-20T08:15:30.100Z", "20/12/2026");

        assertThatThrownBy(() -> EventJson.read(json, TYPE, RestaurantSubmittedForReview.class))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void refusesMissingData() {
        String json = VALID.substring(0, VALID.indexOf(",\n \"data\"")) + "}";

        assertThatThrownBy(() -> EventJson.read(json, TYPE, RestaurantSubmittedForReview.class))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void refusesAnotherEventType() {
        String json = VALID.replace("\"RestaurantSubmittedForReview\"", "\"RestaurantApproved\"");

        assertThatThrownBy(() -> EventJson.read(json, TYPE, RestaurantSubmittedForReview.class))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("RestaurantApproved");
    }
}
