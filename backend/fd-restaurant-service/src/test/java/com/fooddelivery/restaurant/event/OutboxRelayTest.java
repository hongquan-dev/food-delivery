package com.fooddelivery.restaurant.event;

import com.fooddelivery.dto.requestid.RequestIds;
import com.fooddelivery.restaurant.common.model.OutboxEvent;
import com.fooddelivery.restaurant.config.OutboxProperties;
import com.fooddelivery.restaurant.repository.OutboxEventRepository;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.TimeoutException;
import org.apache.kafka.common.header.Header;
import org.apache.logging.log4j.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link OutboxRelay}: the outbox rows come from a mocked repository, Kafka is a mocked
 * {@link KafkaTemplate} returning completed, failed or never completed futures, and {@link KafkaAdmin} is mocked.
 * The marks are read from the row objects, which the real relay's transaction saves at commit. Time comes from a
 * fixed {@link Clock}.
 */
class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String TOPIC = "restaurant.events.v1";
    private static final String TYPE = "RestaurantSubmittedForReview";
    // Short, so the test of a missing ack takes a fraction of a second
    private static final Duration SEND_TIMEOUT = Duration.ofMillis(200);
    private static final OutboxProperties PROPERTIES =
            new OutboxProperties(Duration.ofMillis(500), 50, SEND_TIMEOUT, Duration.ofDays(7));

    private final OutboxEventRepository outboxEventRepository = mock(OutboxEventRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
    private final KafkaAdmin kafkaAdmin = mock(KafkaAdmin.class);
    private final OutboxRelay relay =
            new OutboxRelay(outboxEventRepository, kafkaTemplate, kafkaAdmin, PROPERTIES, CLOCK);

    // Records handed to kafkaTemplate.send, in order
    private final List<ProducerRecord<String, String>> sent = new ArrayList<>();

    @BeforeEach
    void lockIsFreeAndTopicsExist() {
        when(outboxEventRepository.tryAdvisoryXactLock(OutboxRelay.RELAY_LOCK_KEY)).thenReturn(true);
        when(kafkaAdmin.initialize()).thenReturn(true);
    }

    @AfterEach
    void clearThreadContext() {
        ThreadContext.clearMap();
    }

    @Test
    void sendsEveryRowInOrderAndMarksItPublished() {
        OutboxEvent first = row(101L, "{\"n\":1}", "req-1");
        OutboxEvent second = row(102L, "{\"n\":2}", null);
        unpublished(first, second);
        kafkaAcksEverything();

        int published = relay.relay();

        assertThat(published).isEqualTo(2);
        assertThat(sent).extracting(ProducerRecord::key).containsExactly("101", "102");
        assertThat(first.getPublishedAt()).isEqualTo(NOW);
        assertThat(second.getPublishedAt()).isEqualTo(NOW);
        assertThat(first.getAttempts()).isZero();
    }

    @Test
    void recordCarriesTheTopicKeyPayloadAndHeadersOfTheRow() {
        unpublished(row(101L, "{\"eventType\":\"RestaurantSubmittedForReview\"}", "req-1"));
        kafkaAcksEverything();

        relay.relay();

        ProducerRecord<String, String> record = sent.getFirst();
        assertThat(record.topic()).isEqualTo(TOPIC);
        assertThat(record.partition()).isNull();
        assertThat(record.key()).isEqualTo("101");
        assertThat(record.value()).isEqualTo("{\"eventType\":\"RestaurantSubmittedForReview\"}");
        assertThat(headers(record)).containsExactlyInAnyOrderEntriesOf(
                Map.of("event-type", TYPE, "x-request-id", "req-1"));
    }

    @Test
    void readsAtMostOneBatchOfUnsentRows() {
        unpublished();

        relay.relay();

        verify(outboxEventRepository).findUnpublished(50);
    }

    @Test
    void failedAckKeepsTheRowUnsentAndStopsTheBatch() {
        OutboxEvent first = row(101L, "{}", null);
        OutboxEvent failing = row(102L, "{}", null);
        OutboxEvent after = row(103L, "{}", null);
        unpublished(first, failing, after);
        when(kafkaTemplate.send(anyRecord())).thenAnswer(invocation -> {
            ProducerRecord<String, String> record = invocation.getArgument(0);
            sent.add(record);
            return "102".equals(record.key())
                    ? CompletableFuture.failedFuture(new KafkaException("Broker may not be available"))
                    : CompletableFuture.completedFuture(result(record));
        });

        int published = relay.relay();

        assertThat(published).isEqualTo(1);
        assertThat(sent).extracting(ProducerRecord::key).containsExactly("101", "102");
        assertThat(first.getPublishedAt()).isEqualTo(NOW);
        assertThat(failing.getPublishedAt()).isNull();
        assertThat(failing.getAttempts()).isEqualTo(1);
        assertThat(failing.getLastError()).isEqualTo("KafkaException: Broker may not be available");
        assertThat(after.getPublishedAt()).isNull();
        assertThat(after.getAttempts()).isZero();
    }

    @Test
    void sendThrowingIsCountedAsAFailure() {
        OutboxEvent failing = row(101L, "{}", null);
        unpublished(failing);
        when(kafkaTemplate.send(anyRecord())).thenThrow(new KafkaException("Send failed"));

        int published = relay.relay();

        assertThat(published).isZero();
        assertThat(failing.getPublishedAt()).isNull();
        assertThat(failing.getAttempts()).isEqualTo(1);
        assertThat(failing.getLastError()).isEqualTo("KafkaException: Send failed");
    }

    @Test
    void failureKeepsTheRootCauseOfAWrappedError() {
        OutboxEvent failing = row(101L, "{}", null);
        unpublished(failing);
        when(kafkaTemplate.send(anyRecord())).thenReturn(CompletableFuture.failedFuture(new KafkaException(
                "Send failed", new TimeoutException("Topic not present in metadata"))));

        relay.relay();

        assertThat(failing.getLastError())
                .isEqualTo("KafkaException: Send failed <- TimeoutException: Topic not present in metadata");
    }

    @Test
    void noAckWithinTheSendTimeoutIsCountedAsAFailure() {
        OutboxEvent failing = row(101L, "{}", null);
        unpublished(failing);
        when(kafkaTemplate.send(anyRecord())).thenReturn(new CompletableFuture<>());

        int published = relay.relay();

        assertThat(published).isZero();
        assertThat(failing.getPublishedAt()).isNull();
        assertThat(failing.getAttempts()).isEqualTo(1);
        assertThat(failing.getLastError()).isEqualTo("No ack within PT0.2S");
    }

    @Test
    void unreadableHeadersAreCountedAsAFailureWithoutSending() {
        OutboxEvent broken = new OutboxEvent(UUID.randomUUID(), 101L, TYPE, TOPIC, "101", "{}", "not json", NOW);
        unpublished(broken);

        int published = relay.relay();

        assertThat(published).isZero();
        assertThat(broken.getAttempts()).isEqualTo(1);
        assertThat(broken.getLastError()).isNotBlank();
        verify(kafkaTemplate, never()).send(anyRecord());
    }

    @Test
    void failureAddsToTheAttemptsOfEarlierRuns() {
        OutboxEvent failing = row(101L, "{}", null);
        unpublished(failing);
        when(kafkaTemplate.send(anyRecord()))
                .thenReturn(CompletableFuture.failedFuture(new KafkaException("down")));

        relay.relay();
        relay.relay();

        assertThat(failing.getAttempts()).isEqualTo(2);
        assertThat(failing.getPublishedAt()).isNull();
    }

    @Test
    void lockHeldByAnotherInstanceSkipsTheRun() {
        when(outboxEventRepository.tryAdvisoryXactLock(OutboxRelay.RELAY_LOCK_KEY)).thenReturn(false);

        int published = relay.relay();

        assertThat(published).isZero();
        verify(outboxEventRepository, never()).findUnpublished(anyInt());
        verifyNoInteractions(kafkaTemplate, kafkaAdmin);
    }

    @Test
    void nothingToSendDoesNotContactKafka() {
        unpublished();

        int published = relay.relay();

        assertThat(published).isZero();
        verifyNoInteractions(kafkaTemplate, kafkaAdmin);
    }

    @Test
    void topicsAreCheckedBeforeTheFirstSendOnly() {
        unpublished(row(101L, "{}", null));
        kafkaAcksEverything();

        relay.relay();
        relay.relay();

        verify(kafkaAdmin, times(1)).initialize();
    }

    @Test
    void failedTopicCheckStillSendsAndIsAskedAgainNextRun() {
        OutboxEvent row = row(101L, "{}", null);
        unpublished(row);
        when(kafkaAdmin.initialize())
                .thenThrow(new IllegalStateException("Could not configure topics"))
                .thenReturn(true);
        kafkaAcksEverything();

        int published = relay.relay();
        relay.relay();

        assertThat(published).isEqualTo(1);
        assertThat(row.getPublishedAt()).isEqualTo(NOW);
        verify(kafkaAdmin, times(2)).initialize();
    }

    @Test
    void requestIdOfTheRowIsInTheThreadContextDuringItsSendOnly() {
        unpublished(row(101L, "{}", "req-1"), row(102L, "{}", null));
        Map<String, String> requestIdDuringSend = new HashMap<>();
        when(kafkaTemplate.send(anyRecord())).thenAnswer(invocation -> {
            ProducerRecord<String, String> record = invocation.getArgument(0);
            requestIdDuringSend.put(record.key(), ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY));
            return CompletableFuture.completedFuture(result(record));
        });

        relay.relay();

        assertThat(requestIdDuringSend.get("101")).isEqualTo("req-1");
        assertThat(requestIdDuringSend.get("102")).isNull();
        assertThat(ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY)).isNull();
    }

    @Test
    void cleanUpDeletesRowsPublishedBeforeTheRetentionInBatchesUntilNoneIsLeft() {
        Instant cutoff = NOW.minus(Duration.ofDays(7));
        when(outboxEventRepository.deletePublishedBefore(cutoff, OutboxRelay.CLEANUP_BATCH_SIZE))
                .thenReturn(OutboxRelay.CLEANUP_BATCH_SIZE, 3, 0);

        int deleted = relay.cleanUp();

        assertThat(deleted).isEqualTo(OutboxRelay.CLEANUP_BATCH_SIZE + 3);
        verify(outboxEventRepository, times(3)).deletePublishedBefore(eq(cutoff), anyInt());
    }

    @Test
    void cleanUpWithNothingDueDeletesNothing() {
        when(outboxEventRepository.deletePublishedBefore(any(Instant.class), anyInt())).thenReturn(0);

        assertThat(relay.cleanUp()).isZero();
        verifyNoInteractions(kafkaTemplate);
    }

    // A row as RestaurantEventWriter writes it, for restaurant restaurantId; requestId null means no x-request-id
    private static OutboxEvent row(long restaurantId, String payload, String requestId) {
        String headers = requestId == null
                ? "{\"event-type\":\"" + TYPE + "\"}"
                : "{\"event-type\":\"" + TYPE + "\",\"x-request-id\":\"" + requestId + "\"}";
        return new OutboxEvent(UUID.randomUUID(), restaurantId, TYPE, TOPIC, Long.toString(restaurantId), payload,
                headers, NOW);
    }

    // Matcher of any record given to kafkaTemplate.send, typed so that send(ProducerRecord) is the overload chosen
    private static ProducerRecord<String, String> anyRecord() {
        return any();
    }

    private void unpublished(OutboxEvent... rows) {
        when(outboxEventRepository.findUnpublished(50)).thenReturn(List.of(rows));
    }

    // Every send completes at once with an ack, and is kept in sent
    private void kafkaAcksEverything() {
        when(kafkaTemplate.send(anyRecord())).thenAnswer(invocation -> {
            ProducerRecord<String, String> record = invocation.getArgument(0);
            sent.add(record);
            return CompletableFuture.completedFuture(result(record));
        });
    }

    // Ack of the record, as if it landed at offset 0 of partition 1
    private static SendResult<String, String> result(ProducerRecord<String, String> record) {
        return new SendResult<>(record, new RecordMetadata(new TopicPartition(record.topic(), 1), 0L, 0, 0L, 0, 0));
    }

    private static Map<String, String> headers(ProducerRecord<String, String> record) {
        Map<String, String> headers = new HashMap<>();
        for (Header header : record.headers()) {
            headers.put(header.key(), new String(header.value(), StandardCharsets.UTF_8));
        }
        return headers;
    }
}
