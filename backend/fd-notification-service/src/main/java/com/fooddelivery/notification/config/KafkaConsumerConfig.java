package com.fooddelivery.notification.config;

import com.fooddelivery.event.InvalidEventException;
import com.fooddelivery.event.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.ExponentialBackOff;

import java.time.Duration;

/**
 * What happens when a Kafka listener of this service throws. Spring Boot puts the {@link DefaultErrorHandler} bean
 * into the listener container factory.
 *
 * <ul>
 *   <li>{@code InvalidEventException} (and the deserialization errors Spring never retries): no retry, the record is
 *       published unchanged, with Spring's exception headers, to {@code <topic>.notification.DLT}, then the next
 *       record is read</li>
 *   <li>any other exception (database down, network, bug): the same record is retried in place, after 1s, 2s, 4s...
 *       up to 30s between tries, forever. The partition waits and its lag grows until the cause is fixed; nothing is
 *       skipped</li>
 * </ul>
 * Also declares the dead letter topic, created by {@code KafkaAdmin} at startup when missing.
 */
@Configuration
public class KafkaConsumerConfig {

    // Consumer name in the dead letter topic names, e.g. "restaurant.events.v1.notification.DLT"
    static final String CONSUMER_NAME = "notification";

    // Pause before the first retry, doubled after each failure up to MAX_RETRY_INTERVAL
    static final Duration FIRST_RETRY_INTERVAL = Duration.ofSeconds(1);
    static final Duration MAX_RETRY_INTERVAL = Duration.ofSeconds(30);

    // Dead letters wait for someone to look at them, so they are kept longer than the 7 days of the source topic
    static final Duration DEAD_LETTER_RETENTION = Duration.ofDays(30);

    // Error handler of every listener, publishing dead letters with the auto-configured KafkaTemplate
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        return errorHandler(new DeadLetterPublishingRecoverer(kafkaTemplate, KafkaConsumerConfig::deadLetterOf),
                retryBackOff());
    }

    // restaurant.events.v1.notification.DLT, 3 partitions like its source, replication 1 (single local broker)
    @Bean
    public NewTopic restaurantEventsDeadLetterTopic() {
        return TopicBuilder.name(Topics.deadLetter(Topics.RESTAURANT_EVENTS, CONSUMER_NAME))
                .partitions(3)
                .replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, Long.toString(DEAD_LETTER_RETENTION.toMillis()))
                .build();
    }

    // Package-private so tests can pass a recoverer and a back-off of their own
    static DefaultErrorHandler errorHandler(ConsumerRecordRecoverer recoverer, BackOff backOff) {
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(InvalidEventException.class);
        return handler;
    }

    // 1s, 2s, 4s... capped at 30s, with no limit on the number of tries or the total time
    static ExponentialBackOff retryBackOff() {
        ExponentialBackOff backOff = new ExponentialBackOff(FIRST_RETRY_INTERVAL.toMillis(), 2.0);
        backOff.setMaxInterval(MAX_RETRY_INTERVAL.toMillis());
        backOff.setMaxElapsedTime(Long.MAX_VALUE);
        return backOff;
    }

    // Dead letter topic of the record's topic; partition -1 lets the producer choose it from the key
    static TopicPartition deadLetterOf(ConsumerRecord<?, ?> record, Exception exception) {
        return new TopicPartition(Topics.deadLetter(record.topic(), CONSUMER_NAME), -1);
    }
}
