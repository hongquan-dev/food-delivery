package com.fooddelivery.id.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link IdUtils}, without Spring, through its public methods only.
 */
class IdUtilsTest {

    @ParameterizedTest
    @EnumSource(EntityType.class)
    void generateGivesFourteenDigitIdWithTheTypeAndCurrentTime(EntityType type) {
        long before = Instant.now().getEpochSecond();
        long id = IdUtils.generate(type);
        long after = Instant.now().getEpochSecond();

        assertThat(String.valueOf(id)).hasSize(14);
        assertThat(id).isLessThan(1L << 53);
        assertThat(IdUtils.decodeObjectType(id)).isEqualTo(type);
        assertThat(IdUtils.decodeObjectTypeCode(id)).isEqualTo(type.getCode());
        assertThat(IdUtils.decodeTimestamp(id)).isBetween(before, after);
    }

    // 1000 IDs fit in the 3-digit sequence, so they are all different even when generated in the same second
    @Test
    void generateIsThreadSafe() throws Exception {
        int threads = 8;
        int idsPerThread = 125;

        List<Callable<List<Long>>> tasks = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            tasks.add(() -> {
                List<Long> ids = new ArrayList<>();
                for (int i = 0; i < idsPerThread; i++) {
                    ids.add(IdUtils.generate(EntityType.ORDER));
                }
                return ids;
            });
        }

        Set<Long> all = new HashSet<>();
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            for (Future<List<Long>> future : executor.invokeAll(tasks)) {
                all.addAll(future.get());
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(all).hasSize(threads * idsPerThread);
    }

    @Test
    void decodersReadEachPartOfTheId() {
        long id = 17290500004007L;

        assertThat(IdUtils.decodeObjectType(id)).isEqualTo(EntityType.ORDER);
        assertThat(IdUtils.decodeObjectTypeCode(id)).isEqualTo(4);
        assertThat(IdUtils.decodeTimestamp(id)).isEqualTo(1729050000L);
    }

    @Test
    void decodeTimestampAcceptsTheSmallestAndLargest14DigitNumbers() {
        assertThat(IdUtils.decodeTimestamp(10_000_000_000_000L)).isEqualTo(1_000_000_000L);
        assertThat(IdUtils.decodeTimestamp(99_999_999_999_999L)).isEqualTo(9_999_999_999L);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, 9_999_999_999_999L, 100_000_000_000_000L, -17290500004007L})
    void decodersRejectIdsThatAreNotFourteenDigits(long id) {
        assertThatThrownBy(() -> IdUtils.decodeTimestamp(id)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdUtils.decodeObjectType(id)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdUtils.decodeObjectTypeCode(id)).isInstanceOf(IllegalArgumentException.class);
    }

    // 11th digit 0 and 7 are not EntityType codes. decodeTimestamp only checks the length, as its Javadoc says
    @ParameterizedTest
    @ValueSource(longs = {17290500000007L, 17290500007007L})
    void typeDecodersRejectUnknownTypeDigit(long id) {
        assertThatThrownBy(() -> IdUtils.decodeObjectType(id)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdUtils.decodeObjectTypeCode(id)).isInstanceOf(IllegalArgumentException.class);
        assertThat(IdUtils.decodeTimestamp(id)).isEqualTo(1729050000L);
    }
}
