package com.fooddelivery.restaurant.event;

import com.fooddelivery.dto.requestid.RequestIds;
import com.fooddelivery.event.EventEnvelope;
import com.fooddelivery.event.EventHeaders;
import com.fooddelivery.event.EventJson;
import com.fooddelivery.event.Topics;
import com.fooddelivery.event.restaurant.RestaurantSubmittedForReview;
import com.fooddelivery.restaurant.common.model.OutboxEvent;
import com.fooddelivery.restaurant.common.model.Restaurant;
import com.fooddelivery.restaurant.repository.OutboxEventRepository;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.ThreadContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Writes the events of the restaurants (topic {@code restaurant.events.v1}) to the {@code outbox_events} table; the
 * relay sends them to Kafka later. Nothing here talks to Kafka, so a request still succeeds while Kafka is down.
 *
 * <p>Each method must run inside the transaction of the change it describes ({@link Propagation#MANDATORY}: called
 * without one, it throws instead of writing an event on its own), so the event is committed if and only if the change
 * is. Called by the business services after their data is saved, never on an error path.
 *
 * <p>Every row gets the envelope written by {@code EventJson}, the restaurant ID as key, and the {@code event-type}
 * header; the {@code x-request-id} header too when the current thread handles a request with a valid ID.
 */
@Component
public class RestaurantEventWriter {
    private static final Logger log = LogManager.getLogger(RestaurantEventWriter.class);

    // Envelope field producer: the module name of this service
    static final String PRODUCER = "fd-restaurant-service";

    // Only writes the headers map, a plain JSON object
    private static final JsonMapper HEADERS_JSON = JsonMapper.builder().build();

    private final OutboxEventRepository outboxEventRepository;
    private final Clock clock;

    public RestaurantEventWriter(OutboxEventRepository outboxEventRepository, Clock clock) {
        this.outboxEventRepository = outboxEventRepository;
        this.clock = clock;
    }

    /**
     * Records that an owner created a restaurant, which sends it for review for the first time: a
     * {@code RestaurantSubmittedForReview} with {@code fromStatus} {@code null}.
     *
     * @param restaurant the saved restaurant, with its ID and {@code submittedAt}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void restaurantCreated(Restaurant restaurant) {
        write(restaurant.getId(), RestaurantSubmittedForReview.EVENT_TYPE, RestaurantSubmittedForReview.EVENT_VERSION,
                RestaurantSubmittedForReview.created(restaurant.getId(), restaurant.getOwnerUserId(),
                        restaurant.getName(), restaurant.getAddress(), restaurant.getPhoneNumber(),
                        submittedAt(restaurant)));
    }

    /**
     * Records that an owner sent a rejected restaurant for review again: a {@code RestaurantSubmittedForReview} with
     * {@code fromStatus} {@code "REJECTED"}.
     *
     * @param restaurant         the restaurant after the change, with the corrected info and the new
     *                           {@code submittedAt}
     * @param previousReviewNote reason of the rejection, read before the restaurant cleared it; {@code null} if none
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void restaurantResubmitted(Restaurant restaurant, String previousReviewNote) {
        write(restaurant.getId(), RestaurantSubmittedForReview.EVENT_TYPE, RestaurantSubmittedForReview.EVENT_VERSION,
                RestaurantSubmittedForReview.resubmitted(restaurant.getId(), restaurant.getOwnerUserId(),
                        restaurant.getName(), restaurant.getAddress(), restaurant.getPhoneNumber(),
                        submittedAt(restaurant), previousReviewNote));
    }

    private void write(long restaurantId, String eventType, int eventVersion, Object data) {
        Instant now = Instant.now(clock);
        EventEnvelope<Object> envelope = EventEnvelope.create(eventType, eventVersion, PRODUCER, now, data);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(EventHeaders.EVENT_TYPE, eventType);
        String requestId = ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY);
        if (RequestIds.isValid(requestId)) {
            headers.put(EventHeaders.REQUEST_ID, requestId);
        }

        outboxEventRepository.save(new OutboxEvent(envelope.eventId(), restaurantId, eventType,
                Topics.RESTAURANT_EVENTS, Long.toString(restaurantId), EventJson.write(envelope),
                HEADERS_JSON.writeValueAsString(headers), now));
        log.info("Queued event {} {} of restaurant {}", eventType, envelope.eventId(), restaurantId);
    }

    // The restaurant stores local times in the zone of the clock (see ClockConfig); events carry UTC instants
    private Instant submittedAt(Restaurant restaurant) {
        return restaurant.getSubmittedAt().atZone(clock.getZone()).toInstant();
    }
}
