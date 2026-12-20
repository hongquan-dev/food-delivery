package com.fooddelivery.notification.service;

import com.fooddelivery.notification.config.NotificationProperties;
import com.fooddelivery.notification.repository.NotificationRepository;
import com.fooddelivery.notification.repository.ProcessedEventRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link NotificationCleanupService} with mocked repositories and a fixed {@link Clock}: the cutoff is
 * the retention before now, and each table is deleted in batches of the configured size until none is left.
 */
class NotificationCleanupServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00Z");
    private static final Instant CUTOFF = NOW.minus(Duration.ofDays(90));
    private static final int BATCH = 2;

    private final NotificationRepository notificationRepository = mock(NotificationRepository.class);
    private final ProcessedEventRepository processedEventRepository = mock(ProcessedEventRepository.class);
    private final NotificationCleanupService service = new NotificationCleanupService(notificationRepository,
            processedEventRepository, new NotificationProperties(Duration.ofDays(90), BATCH),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void notificationsOlderThanTheRetentionAreDeletedInBatchesUntilNoneIsLeft() {
        when(notificationRepository.deleteCreatedBefore(CUTOFF, BATCH)).thenReturn(BATCH, 1, 0);

        NotificationCleanupService.Deleted deleted = service.cleanUp();

        assertThat(deleted.notifications()).isEqualTo(BATCH + 1);
        verify(notificationRepository, times(3)).deleteCreatedBefore(eq(CUTOFF), anyInt());
    }

    @Test
    void processedEventsOfTheSameAgeAreDeletedToo() {
        when(processedEventRepository.deleteProcessedBefore(CUTOFF, BATCH)).thenReturn(BATCH, 0);

        NotificationCleanupService.Deleted deleted = service.cleanUp();

        assertThat(deleted.processedEvents()).isEqualTo(BATCH);
        verify(processedEventRepository, times(2)).deleteProcessedBefore(eq(CUTOFF), anyInt());
    }

    @Test
    void nothingDueDeletesNothing() {
        when(notificationRepository.deleteCreatedBefore(any(Instant.class), anyInt())).thenReturn(0);
        when(processedEventRepository.deleteProcessedBefore(any(Instant.class), anyInt())).thenReturn(0);

        assertThat(service.cleanUp()).isEqualTo(new NotificationCleanupService.Deleted(0, 0));
    }
}
