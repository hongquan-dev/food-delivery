package com.fooddelivery.restaurant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Settings of {@code OutboxRelay}, bound at startup from the {@code restaurant.outbox.*} properties of
 * {@code application.properties}, where each property is described. The two schedules,
 * {@code restaurant.outbox.poll-interval} and {@code restaurant.outbox.cleanup-cron}, are read by {@code @Scheduled}
 * directly; the poll interval is bound here too so that a bad value is refused.
 *
 * <p>Checked when bound: a non-positive duration or a batch size below 1 throws, so the application refuses to start.
 * Immutable.
 *
 * @param pollInterval pause between the end of one relay run and the start of the next (default 500ms)
 * @param batchSize    rows sent per run at most, oldest first (default 50)
 * @param sendTimeout  how long the relay waits for Kafka's ack of one message before counting it as failed; kept
 *                     above the producer's {@code delivery.timeout.ms}, so the producer normally gives up first
 *                     (default 20s)
 * @param retention    how long a sent row is kept before the cleanup job deletes it, as long as the topic keeps
 *                     the message (default 7d)
 */
@ConfigurationProperties(prefix = "restaurant.outbox")
public record OutboxProperties(@DefaultValue("500ms") Duration pollInterval, @DefaultValue("50") int batchSize,
                               @DefaultValue("20s") Duration sendTimeout, @DefaultValue("7d") Duration retention) {

    public OutboxProperties {
        requirePositive("restaurant.outbox.poll-interval", pollInterval, "500ms");
        if (batchSize < 1) {
            throw new IllegalArgumentException("restaurant.outbox.batch-size must be at least 1, got " + batchSize);
        }
        requirePositive("restaurant.outbox.send-timeout", sendTimeout, "20s");
        requirePositive("restaurant.outbox.retention", retention, "7d");
    }

    // Throws when the duration is null, zero or negative; example is shown in the message
    private static void requirePositive(String name, Duration value, String example) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(name + " must be a positive duration, e.g. " + example);
        }
    }
}
