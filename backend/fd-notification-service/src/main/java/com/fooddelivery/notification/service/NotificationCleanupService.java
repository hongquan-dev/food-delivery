package com.fooddelivery.notification.service;

import com.fooddelivery.notification.config.NotificationProperties;
import com.fooddelivery.notification.repository.NotificationRepository;
import com.fooddelivery.notification.repository.ProcessedEventRepository;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.function.IntSupplier;

/**
 * Deletes what is older than {@code notification.retention} (default 90 days), on the schedule
 * {@code notification.cleanup-cron}: notifications with their read state, and the {@code processed_events} rows of the
 * same age.
 *
 * <p>A processed event is only needed while the topic may deliver it again, which is far shorter than the retention
 * (the topic keeps 7 days). Each statement deletes at most {@code notification.cleanup-batch-size} rows in its own
 * transaction, repeated until none is left, so the APIs and the Kafka listener are never blocked long. A failure is
 * logged by the scheduler and the next run tries again.
 */
@Service
public class NotificationCleanupService {
    private static final Logger log = LogManager.getLogger(NotificationCleanupService.class);

    /**
     * Rows deleted by one run.
     *
     * @param notifications   notifications deleted, their read state included
     * @param processedEvents {@code processed_events} rows deleted
     */
    public record Deleted(int notifications, int processedEvents) {}

    private final NotificationRepository notificationRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final NotificationProperties properties;
    private final Clock clock;

    public NotificationCleanupService(NotificationRepository notificationRepository,
                                      ProcessedEventRepository processedEventRepository,
                                      NotificationProperties properties, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.processedEventRepository = processedEventRepository;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Deletes the notifications created and the events handled more than {@code notification.retention} ago.
     *
     * @return the rows deleted
     */
    @Scheduled(cron = "${notification.cleanup-cron:0 45 * * * *}")
    public Deleted cleanUp() {
        Instant cutoff = clock.instant().minus(properties.retention());
        int batchSize = properties.cleanupBatchSize();
        int notifications = deleteAll(() -> notificationRepository.deleteCreatedBefore(cutoff, batchSize));
        int processedEvents = deleteAll(() -> processedEventRepository.deleteProcessedBefore(cutoff, batchSize));

        if (notifications > 0 || processedEvents > 0) {
            log.info("[CLEANUP] Deleted {} notifications and {} processed events older than {}", notifications,
                    processedEvents, cutoff);
        }
        return new Deleted(notifications, processedEvents);
    }

    // Calls one batch delete until it deletes nothing, and returns the total
    private static int deleteAll(IntSupplier deleteBatch) {
        int total = 0;
        int deleted;
        do {
            deleted = deleteBatch.getAsInt();
            total += deleted;
        } while (deleted > 0);
        return total;
    }
}
