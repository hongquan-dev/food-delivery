package com.fooddelivery.dto.response;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Unit tests of {@link ApiStatus}, without Spring.
 */
class ApiStatusTest {

    // The codes are part of the API: clients branch on them, so they must not change by accident
    @Test
    void everyStatusHasItsHttpValueAndDefaultCode() {
        assertThat(ApiStatus.values())
                .extracting(ApiStatus::value, ApiStatus::code)
                .containsExactly(
                        tuple(200, "SUCCESS"),
                        tuple(201, "SUCCESS"),
                        tuple(202, "SUCCESS"),
                        tuple(400, "BAD_REQUEST"),
                        tuple(401, "UNAUTHORIZED"),
                        tuple(403, "FORBIDDEN"),
                        tuple(404, "NOT_FOUND"),
                        tuple(405, "METHOD_NOT_ALLOWED"),
                        tuple(409, "CONFLICT"),
                        tuple(413, "PAYLOAD_TOO_LARGE"),
                        tuple(415, "UNSUPPORTED_MEDIA_TYPE"),
                        tuple(422, "UNPROCESSABLE_ENTITY"),
                        tuple(429, "TOO_MANY_REQUESTS"),
                        tuple(500, "INTERNAL_ERROR"),
                        tuple(502, "BAD_GATEWAY"),
                        tuple(503, "SERVICE_UNAVAILABLE"),
                        tuple(504, "GATEWAY_TIMEOUT"));
    }

    @ParameterizedTest
    @EnumSource(ApiStatus.class)
    void isSuccessIsTrueExactlyFor2xx(ApiStatus status) {
        assertThat(status.isSuccess()).isEqualTo(status.value() >= 200 && status.value() < 300);
    }
}
