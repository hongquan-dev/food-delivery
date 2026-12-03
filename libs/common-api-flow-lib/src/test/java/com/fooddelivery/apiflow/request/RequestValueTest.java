package com.fooddelivery.apiflow.request;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link RequestValue}: conversions of a present, absent or malformed value.
 */
class RequestValueTest {

    @Test
    void asStringReturnsTheTextAsReceived() {
        assertThat(RequestValue.of(" web ").asString()).isEqualTo(" web ");
    }

    @Test
    void absentValueConvertsToNull() {
        RequestValue absent = RequestValue.of(null);

        assertThat(absent.asString()).isNull();
        assertThat(absent.asInt()).isNull();
        assertThat(absent.asLong()).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"7|7", "' 12 '|12", "-5|-5", "2147483647|2147483647",
            "-2147483648|-2147483648"})
    void asIntParsesAnIntegerIgnoringSurroundingSpaces(String value, int expected) {
        assertThat(RequestValue.of(value).asInt()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "abc", "1.5", "2147483648", "-2147483649"})
    void asIntReturnsNullForTextThatIsNotAnIntInRange(String value) {
        assertThat(RequestValue.of(value).asInt()).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"' 17939522301001 '|17939522301001", "-5|-5",
            "9223372036854775807|9223372036854775807", "-9223372036854775808|-9223372036854775808"})
    void asLongParsesALongIgnoringSurroundingSpaces(String value, long expected) {
        assertThat(RequestValue.of(value).asLong()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "1.5", "9223372036854775808", "-9223372036854775809"})
    void asLongReturnsNullForTextThatIsNotALongInRange(String value) {
        assertThat(RequestValue.of(value).asLong()).isNull();
    }

    @Test
    void toStringReturnsTheValueOrNullText() {
        assertThat(RequestValue.of("abc")).hasToString("abc");
        assertThat(RequestValue.of(null)).hasToString("null");
    }
}
