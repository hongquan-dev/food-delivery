package com.fooddelivery.dto.response;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of {@link PageMeta#of}, without Spring.
 */
class PageMetaTest {

    @Test
    void ofKeepsPageSizeAndTotalElements() {
        assertThat(PageMeta.of(1, 10, 25)).isEqualTo(new PageMeta(1, 10, 25, 3));
    }

    @ParameterizedTest
    @CsvSource({
            "10, 0, 0",
            "10, 1, 1",
            "10, 10, 1",
            "10, 11, 2",
            "1, 7, 7"
    })
    void ofRoundsTotalPagesUp(int size, long totalElements, int expectedTotalPages) {
        assertThat(PageMeta.of(0, size, totalElements).totalPages()).isEqualTo(expectedTotalPages);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void ofGivesZeroPagesWhenSizeIsNotPositive(int size) {
        assertThat(PageMeta.of(0, size, 50).totalPages()).isZero();
    }

    @Test
    void ofHandlesTotalsLargerThanAnInt() {
        long totalElements = 3L * Integer.MAX_VALUE;

        assertThat(PageMeta.of(0, 10, totalElements).totalPages())
                .isEqualTo((int) ((totalElements + 9) / 10));
    }

    // Regression: a double division lost the remainder above 2^53 and gave one page too few
    @Test
    void ofIsExactForTotalsAbove2To53() {
        long totalElements = (1L << 53) + 1;
        int size = 1 << 23;

        assertThat(PageMeta.of(0, size, totalElements).totalPages()).isEqualTo((1 << 30) + 1);
    }
}
