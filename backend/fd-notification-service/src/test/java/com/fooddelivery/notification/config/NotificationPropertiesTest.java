package com.fooddelivery.notification.config;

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
 * Unit tests of {@link NotificationProperties}: the checks of the compact constructor, called directly, and the
 * defaults, bound from a map of {@code notification.*} properties by Spring Boot's {@link Binder} as at startup.
 */
class NotificationPropertiesTest {

    @Test
    void defaultsApplyWhenNothingIsBound() {
        NotificationProperties properties = bind(Map.of());

        assertThat(properties.retention()).isEqualTo(Duration.ofDays(90));
        assertThat(properties.cleanupBatchSize()).isEqualTo(500);
    }

    @Test
    void boundValuesOverrideTheDefaults() {
        NotificationProperties properties = bind(Map.of(
                "notification.retention", "1m",
                "notification.cleanup-batch-size", "10"));

        assertThat(properties.retention()).isEqualTo(Duration.ofMinutes(1));
        assertThat(properties.cleanupBatchSize()).isEqualTo(10);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void nonPositiveRetentionIsRejected(Long seconds) {
        Duration retention = seconds == null ? null : Duration.ofSeconds(seconds);

        assertThatThrownBy(() -> new NotificationProperties(retention, 500))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("notification.retention must be a positive duration");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void batchSizeBelowOneIsRejected(int batchSize) {
        assertThatThrownBy(() -> new NotificationProperties(Duration.ofDays(90), batchSize))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("notification.cleanup-batch-size must be at least 1");
    }

    private static NotificationProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("notification", NotificationProperties.class);
    }
}
