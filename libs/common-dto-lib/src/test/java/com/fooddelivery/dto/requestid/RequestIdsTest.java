package com.fooddelivery.dto.requestid;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of {@link RequestIds}: which request IDs are accepted as they are, and that an invalid or missing one is
 * replaced by a new valid one.
 */
class RequestIdsTest {

    @ParameterizedTest
    @ValueSource(strings = {"3f2a9c1e-7b4d-4e0a-9f1c-2d6e8b5a7c30", "a", "req_1.2-3",
            "1234567890123456789012345678901234567890123456789012345678901234"})
    void lettersDigitsDotsUnderscoresAndHyphensUpTo64AreKept(String requestId) {
        assertThat(RequestIds.isValid(requestId)).isTrue();
        assertThat(RequestIds.orGenerate(requestId)).isEqualTo(requestId);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"has space", "a=b", "x\ny", "đơn-hàng",
            "12345678901234567890123456789012345678901234567890123456789012345"})
    void anythingElseIsReplacedByANewValidId(String requestId) {
        String result = RequestIds.orGenerate(requestId);

        assertThat(RequestIds.isValid(requestId)).isFalse();
        assertThat(result).isNotEqualTo(requestId);
        assertThat(RequestIds.isValid(result)).isTrue();
    }

    @Test
    void everyGeneratedIdIsNew() {
        assertThat(RequestIds.orGenerate(null)).isNotEqualTo(RequestIds.orGenerate(null));
    }
}
