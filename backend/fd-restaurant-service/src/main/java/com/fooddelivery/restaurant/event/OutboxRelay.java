package com.fooddelivery.restaurant.event;

import com.fooddelivery.dto.requestid.RequestIds;
import com.fooddelivery.event.EventHeaders;
import com.fooddelivery.restaurant.common.model.OutboxEvent;
import com.fooddelivery.restaurant.config.OutboxProperties;
import com.fooddelivery.restaurant.repository.OutboxEventRepository;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.ThreadContext;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Job that sends the rows of {@code outbox_events} to Kafka, oldest first, and deletes the sent rows once they are
 * old enough. Requests never call Kafka: {@code RestaurantEventWriter} only writes rows, so a request succeeds even
 * when Kafka is down, and the rows wait here until it is back.
 *
 * <p>{@link #relay()} runs every {@code restaurant.outbox.poll-interval} after the previous run ended. Each run:
 * <ul>
 *   <li>takes the advisory lock {@link #RELAY_LOCK_KEY} for its transaction, or does nothing if another instance
 *       holds it, so two instances never send the same rows</li>
 *   <li>reads at most {@code restaurant.outbox.batch-size} unsent rows in {@code id} order</li>
 *   <li>sends them one at a time with their key and headers, waiting up to {@code restaurant.outbox.send-timeout}
 *       for each ack, and marks each acknowledged row as published</li>
 *   <li>on the first failure, counts it on that row and stops, so no later row overtakes it; the next run starts
 *       again from that row</li>
 * </ul>
 * A row can reach Kafka twice (acknowledged, then the service dies before the commit): delivery is at least once and
 * consumers deduplicate on {@code eventId}.
 *
 * <p>{@link #cleanUp()} runs on {@code restaurant.outbox.cleanup-cron} and deletes rows published more than
 * {@code restaurant.outbox.retention} ago. Unsent rows are never deleted.
 */
@Component
public class OutboxRelay {
    private static final Logger log = LogManager.getLogger(OutboxRelay.class);

    // Key of the advisory lock held by a relay run, unique among the advisory locks of FD_restaurant_db
    static final long RELAY_LOCK_KEY = 820_001L;

    // Sent rows deleted per statement by the cleanup job, so no statement holds a lock on the table long
    static final int CLEANUP_BATCH_SIZE = 500;

    private static final JsonMapper HEADERS_JSON = JsonMapper.builder().build();
    private static final TypeReference<Map<String, String>> HEADERS_TYPE = new TypeReference<>() {};

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final KafkaAdmin kafkaAdmin;
    private final OutboxProperties properties;
    private final Clock clock;

    // True once KafkaAdmin confirmed the topics exist. Until then each run that has rows to send asks it first,
    // because Kafka may have been down at startup and the broker does not create topics by itself
    private volatile boolean topicsReady;

    public OutboxRelay(OutboxEventRepository outboxEventRepository, KafkaTemplate<String, String> kafkaTemplate,
                       KafkaAdmin kafkaAdmin, OutboxProperties properties, Clock clock) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.kafkaAdmin = kafkaAdmin;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Sends one batch of unsent rows, see the class description. The marks are saved when the transaction commits,
     * also after a failure, so {@code attempts} and {@code last_error} are kept.
     *
     * @return number of rows published by this run, {@code 0} when there was nothing to send, the lock was held by
     *         another instance or the first row failed
     */
    @Scheduled(fixedDelayString = "${restaurant.outbox.poll-interval:500ms}")
    @Transactional
    public int relay() {
        if (!outboxEventRepository.tryAdvisoryXactLock(RELAY_LOCK_KEY)) {
            return 0;
        }
        List<OutboxEvent> batch = outboxEventRepository.findUnpublished(properties.batchSize());
        if (batch.isEmpty()) {
            return 0;
        }
        ensureTopics();

        int published = 0;
        for (OutboxEvent event : batch) {
            if (!publish(event)) {
                break;
            }
            published++;
        }
        return published;
    }

    /**
     * Deletes the rows published more than {@code restaurant.outbox.retention} ago, in statements of
     * {@link #CLEANUP_BATCH_SIZE} rows until none is left. A failure is logged by the scheduler and the next run
     * tries again.
     *
     * @return number of rows deleted
     */
    @Scheduled(cron = "${restaurant.outbox.cleanup-cron:0 30 * * * *}")
    public int cleanUp() {
        Instant cutoff = clock.instant().minus(properties.retention());
        int total = 0;
        int deleted;
        do {
            deleted = outboxEventRepository.deletePublishedBefore(cutoff, CLEANUP_BATCH_SIZE);
            total += deleted;
        } while (deleted > 0);

        if (total > 0) {
            log.info("[OUTBOX] Deleted {} rows published before {}", total, cutoff);
        }
        return total;
    }

    // Asks KafkaAdmin to create the missing topics, until it succeeds once. A failure is only logged: the send that
    // follows fails too while Kafka is down, and is counted on the row
    private void ensureTopics() {
        if (topicsReady) {
            return;
        }
        try {
            topicsReady = kafkaAdmin.initialize();
        } catch (RuntimeException e) {
            log.warn("[OUTBOX] Could not check the topics, Kafka may be down: {}", describe(e));
        }
    }

    // Sends one row and waits for its ack; true if Kafka acknowledged it, false after recording the failure on the
    // row. The row's x-request-id goes into the ThreadContext meanwhile, so these logs match the request's
    private boolean publish(OutboxEvent event) {
        try {
            Map<String, String> headers = HEADERS_JSON.readValue(event.getHeaders(), HEADERS_TYPE);
            String requestId = headers.get(EventHeaders.REQUEST_ID);
            if (requestId != null) {
                ThreadContext.put(RequestIds.THREAD_CONTEXT_KEY, requestId);
            }

            ProducerRecord<String, String> record = new ProducerRecord<>(event.getTopic(), null,
                    event.getMessageKey(), event.getPayload(), toKafkaHeaders(headers));
            SendResult<String, String> result = kafkaTemplate.send(record)
                    .get(properties.sendTimeout().toMillis(), TimeUnit.MILLISECONDS);

            event.markPublished(clock.instant());
            RecordMetadata metadata = result.getRecordMetadata();
            log.info("[OUTBOX] Published {} {} of {} to {}-{}@{}", event.getEventType(), event.getEventId(),
                    event.getAggregateId(), metadata.topic(), metadata.partition(), metadata.offset());
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return fail(event, "Interrupted while waiting for the ack");
        } catch (ExecutionException e) {
            return fail(event, describe(e.getCause()));
        } catch (TimeoutException e) {
            return fail(event, "No ack within " + properties.sendTimeout());
        } catch (RuntimeException e) {
            // Thrown by send itself, e.g. KafkaException, or by unreadable headers JSON
            return fail(event, describe(e));
        } finally {
            ThreadContext.remove(RequestIds.THREAD_CONTEXT_KEY);
        }
    }

    // Records the failure on the row and returns false, which stops the batch
    private static boolean fail(OutboxEvent event, String error) {
        event.recordFailure(error);
        log.warn("[OUTBOX] Could not publish {} {} of {} (failure {}), the batch stops: {}", event.getEventType(),
                event.getEventId(), event.getAggregateId(), event.getAttempts(), error);
        return false;
    }

    // Header name -> value as Kafka headers, values in UTF-8
    private static List<Header> toKafkaHeaders(Map<String, String> headers) {
        List<Header> kafkaHeaders = new ArrayList<>(headers.size());
        headers.forEach((name, value) -> kafkaHeaders.add(
                new RecordHeader(name, value.getBytes(StandardCharsets.UTF_8))));
        return kafkaHeaders;
    }

    // The error and, when it wraps another, its root cause, which says what really happened, e.g.
    // "KafkaException: Send failed <- TimeoutException: Topic restaurant.events.v1 not present in metadata after
    // 5000 ms."
    private static String describe(Throwable error) {
        if (error == null) {
            return "unknown error";
        }
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root == error ? oneLine(error) : oneLine(error) + " <- " + oneLine(root);
    }

    // Class and message, e.g. "KafkaException: Send failed", or only the class when there is no message
    private static String oneLine(Throwable error) {
        return error.getMessage() == null
                ? error.getClass().getSimpleName()
                : error.getClass().getSimpleName() + ": " + error.getMessage();
    }
}
