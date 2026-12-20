package com.fooddelivery.restaurant.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link OutboxProperties}: the checks of the compact constructor, called directly, and the defaults,
 * bound from a map of {@code restaurant.outbox.*} properties by Spring Boot's {@link Binder} as at startup.
 */
class OutboxPropertiesTest {

    private static final Duration SECOND = Duration.ofSeconds(1);

    @Test
    void defaultsApplyWhenNothingIsBound() {
        OutboxProperties properties = bind(Map.of());

        assertThat(properties.pollInterval()).isEqualTo(Duration.ofMillis(500));
        assertThat(properties.batchSize()).isEqualTo(50);
        assertThat(properties.sendTimeout()).isEqualTo(Duration.ofSeconds(20));
        assertThat(properties.retention()).isEqualTo(Duration.ofDays(7));
    }

    @Test
    void boundValuesOverrideTheDefaults() {
        OutboxProperties properties = bind(Map.of(
                "restaurant.outbox.poll-interval", "2s",
                "restaurant.outbox.batch-size", "10",
                "restaurant.outbox.send-timeout", "30s",
                "restaurant.outbox.retention", "1d"));

        assertThat(properties.pollInterval()).isEqualTo(Duration.ofSeconds(2));
        assertThat(properties.batchSize()).isEqualTo(10);
        assertThat(properties.sendTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(properties.retention()).isEqualTo(Duration.ofDays(1));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void nonPositivePollIntervalIsRejected(Long millis) {
        Duration pollInterval = millis == null ? null : Duration.ofMillis(millis);

        assertThatThrownBy(() -> new OutboxProperties(pollInterval, 50, SECOND, SECOND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("restaurant.outbox.poll-interval must be a positive duration");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void batchSizeBelowOneIsRejected(int batchSize) {
        assertThatThrownBy(() -> new OutboxProperties(SECOND, batchSize, SECOND, SECOND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("restaurant.outbox.batch-size must be at least 1");
    }

    @Test
    void batchSizeOfOneIsAccepted() {
        assertThat(new OutboxProperties(SECOND, 1, SECOND, SECOND).batchSize()).isEqualTo(1);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void nonPositiveSendTimeoutIsRejected(Long millis) {
        Duration sendTimeout = millis == null ? null : Duration.ofMillis(millis);

        assertThatThrownBy(() -> new OutboxProperties(SECOND, 50, sendTimeout, SECOND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("restaurant.outbox.send-timeout must be a positive duration");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void nonPositiveRetentionIsRejected(Long millis) {
        Duration retention = millis == null ? null : Duration.ofMillis(millis);

        assertThatThrownBy(() -> new OutboxProperties(SECOND, 50, SECOND, retention))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("restaurant.outbox.retention must be a positive duration");
    }

    // Binds as Spring Boot does at startup for @ConfigurationProperties(prefix = "restaurant.outbox")
    private static OutboxProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("restaurant.outbox", OutboxProperties.class);
    }
}
