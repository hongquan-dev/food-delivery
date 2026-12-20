package com.fooddelivery.notification.event;

import com.fooddelivery.dto.requestid.RequestIds;
import com.fooddelivery.event.EventEnvelope;
import com.fooddelivery.event.EventHeaders;
import com.fooddelivery.event.EventJson;
import com.fooddelivery.event.InvalidEventException;
import com.fooddelivery.event.Topics;
import com.fooddelivery.event.restaurant.RestaurantSubmittedForReview;
import com.fooddelivery.notification.service.NotificationService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.ThreadContext;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Kafka listener of {@code restaurant.events.v1}, in the consumer group {@code fd-notification-service}
 * ({@code spring.kafka.consumer.group-id}). Holds no business logic: reads the headers, parses the value with
 * {@code EventJson} and calls {@link NotificationService}.
 *
 * <p>For each record:
 * <ul>
 *   <li>the {@code x-request-id} header goes into the Log4j2 {@code ThreadContext} (a new ID when it is missing or
 *       invalid), so the logs of the request that caused the event show up here too</li>
 *   <li>an {@code event-type} this service does not use is skipped: the record is acknowledged and nothing else
 *       happens</li>
 *   <li>a record that cannot be read throws {@code InvalidEventException}: no {@code event-type} header, broken JSON,
 *       a missing required field, or an {@code eventVersion} this code does not know. {@code KafkaConsumerConfig}
 *       sends it to the dead letter topic without retrying</li>
 * </ul>
 * The offset is committed after this method returns, so after the database transaction of the service committed.
 */
@Component
public class RestaurantEventListener {
    private static final Logger log = LogManager.getLogger(RestaurantEventListener.class);

    private final NotificationService notificationService;

    public RestaurantEventListener(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /**
     * Handles one record of {@code restaurant.events.v1}, see the class description.
     *
     * @param record key = restaurant ID, value = event envelope JSON
     */
    @KafkaListener(topics = Topics.RESTAURANT_EVENTS)
    public void onRestaurantEvent(ConsumerRecord<String, String> record) {
        ThreadContext.put(RequestIds.THREAD_CONTEXT_KEY,
                RequestIds.orGenerate(header(record, EventHeaders.REQUEST_ID)));
        try {
            String eventType = header(record, EventHeaders.EVENT_TYPE);
            if (eventType == null) {
                throw new InvalidEventException("Missing header " + EventHeaders.EVENT_TYPE + " at "
                        + position(record));
            }
            if (!RestaurantSubmittedForReview.EVENT_TYPE.equals(eventType)) {
                log.debug("[EVENT] Skipped {} at {}, not used by this service", eventType, position(record));
                return;
            }

            EventEnvelope<RestaurantSubmittedForReview> event = EventJson.read(record.value(),
                    RestaurantSubmittedForReview.EVENT_TYPE, RestaurantSubmittedForReview.class);
            if (event.eventVersion() != RestaurantSubmittedForReview.EVENT_VERSION) {
                throw new InvalidEventException("Unsupported eventVersion " + event.eventVersion() + " of "
                        + eventType + " at " + position(record));
            }
            log.info("[EVENT] Received {} {} at {} | restaurantId={}", eventType, event.eventId(), position(record),
                    event.data().restaurantId());
            notificationService.createFromSubmission(event);
        } finally {
            ThreadContext.remove(RequestIds.THREAD_CONTEXT_KEY);
        }
    }

    // Last value of the header as UTF-8 text, null if absent
    private static String header(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null || header.value() == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }

    // e.g. "restaurant.events.v1-1@42"
    private static String position(ConsumerRecord<String, String> record) {
        return record.topic() + "-" + record.partition() + "@" + record.offset();
    }
}
