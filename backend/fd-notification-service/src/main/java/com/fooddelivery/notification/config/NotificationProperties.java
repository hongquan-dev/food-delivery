package com.fooddelivery.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Settings of {@code NotificationCleanupService}, bound at startup from the {@code notification.*} properties of
 * {@code application.properties}, where each property is described. The schedule, {@code notification.cleanup-cron},
 * is read by {@code @Scheduled} directly.
 *
 * <p>Checked when bound: a non-positive retention or a batch size below 1 throws, so the application refuses to start.
 * Immutable.
 *
 * @param retention        how long a notification, its read state and the processed event it came from are kept
 *                         (default 90d)
 * @param cleanupBatchSize rows deleted per statement by the cleanup, so no statement locks a table long (default 500)
 */
@ConfigurationProperties(prefix = "notification")
public record NotificationProperties(@DefaultValue("90d") Duration retention,
                                     @DefaultValue("500") int cleanupBatchSize) {

    public NotificationProperties {
        if (retention == null || retention.isZero() || retention.isNegative()) {
            throw new IllegalArgumentException("notification.retention must be a positive duration, e.g. 90d");
        }
        if (cleanupBatchSize < 1) {
            throw new IllegalArgumentException(
                    "notification.cleanup-batch-size must be at least 1, got " + cleanupBatchSize);
        }
    }
}
