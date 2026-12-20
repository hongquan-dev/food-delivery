package com.fooddelivery.notification.config;

import com.fooddelivery.event.InvalidEventException;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.util.backoff.BackOffExecution;
import org.springframework.util.backoff.FixedBackOff;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Unit tests of {@link KafkaConsumerConfig}: the error handler is driven as the listener container drives it after a
 * listener threw (exception wrapped in {@link ListenerExecutionFailedException}, mocked {@link Consumer} and
 * container, mocked recoverer, retries without pause); the back-off and the dead letter destination are checked
 * directly.
 */
class KafkaConsumerConfigTest {

    private static final ConsumerRecord<String, String> RECORD =
            new ConsumerRecord<>("restaurant.events.v1", 1, 42L, "17939522302001", "not json");

    private final ConsumerRecordRecoverer recoverer = mock(ConsumerRecordRecoverer.class);
    @SuppressWarnings("unchecked")
    private final Consumer<String, String> consumer = mock(Consumer.class);
    private final MessageListenerContainer container = mock(MessageListenerContainer.class);
    private final DefaultErrorHandler handler =
            KafkaConsumerConfig.errorHandler(recoverer, new FixedBackOff(0L, FixedBackOff.UNLIMITED_ATTEMPTS));

    @Test
    void invalidEventGoesToTheDeadLetterTopicAtOnce() {
        handle(new InvalidEventException("Missing header event-type"));

        verify(recoverer).accept(any(), any());
        verify(consumer, never()).seek(any(TopicPartition.class), anyLong());
    }

    @Test
    void otherFailureRetriesTheSameRecordWithoutDeadLetter() {
        // Thrown by the handler to tell the container the record stays in retry (RecordInRetryException, not public)
        assertThatThrownBy(() -> handle(new IllegalStateException("database down")))
                .hasMessageContaining("in retry");

        verify(recoverer, never()).accept(any(), any());
        verify(consumer).seek(new TopicPartition("restaurant.events.v1", 1), 42L);
    }

    @Test
    void retriesWaitLongerEachTimeUpToThirtySecondsAndNeverStop() {
        BackOffExecution execution = KafkaConsumerConfig.retryBackOff().start();

        List<Long> intervals = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            intervals.add(execution.nextBackOff());
        }

        assertThat(intervals.subList(0, 7)).containsExactly(1000L, 2000L, 4000L, 8000L, 16000L, 30000L, 30000L);
        assertThat(intervals).doesNotContain(BackOffExecution.STOP).allMatch(interval -> interval <= 30000L);
    }

    @Test
    void deadLetterOfARecordIsItsTopicForThisConsumerWithThePartitionLeftToTheProducer() {
        TopicPartition destination = KafkaConsumerConfig.deadLetterOf(RECORD, new InvalidEventException("x"));

        assertThat(destination.topic()).isEqualTo("restaurant.events.v1.notification.DLT");
        assertThat(destination.partition()).isEqualTo(-1);
    }

    // As the container does after the listener threw for RECORD
    private void handle(Exception thrownByListener) {
        handler.handleRemaining(new ListenerExecutionFailedException("Listener failed", thrownByListener),
                List.of(RECORD), consumer, container);
    }
}
