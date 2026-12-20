package com.fooddelivery.restaurant.config;

import com.fooddelivery.event.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import java.time.Duration;

/**
 * Topics this service publishes to. The broker does not create topics by itself ({@code auto.create.topics.enable}
 * is off), so the publisher declares them: Spring's {@code KafkaAdmin} creates a missing one at startup, and
 * {@code OutboxRelay} asks it again before its first send if Kafka was down at startup. An existing topic is left
 * as it is.
 */
@Configuration
public class KafkaTopicConfig {

    // Partitions of restaurant.events.v1: events of one restaurant share a key, so they stay in order on one
    // partition
    static final int RESTAURANT_EVENTS_PARTITIONS = 3;

    // How long the broker keeps a message, as long as a sent outbox row is kept (restaurant.outbox.retention)
    static final Duration RESTAURANT_EVENTS_RETENTION = Duration.ofDays(7);

    // restaurant.events.v1, replication 1 because the local Kafka has a single broker
    @Bean
    public NewTopic restaurantEventsTopic() {
        return TopicBuilder.name(Topics.RESTAURANT_EVENTS)
                .partitions(RESTAURANT_EVENTS_PARTITIONS)
                .replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, Long.toString(RESTAURANT_EVENTS_RETENTION.toMillis()))
                .build();
    }
}
