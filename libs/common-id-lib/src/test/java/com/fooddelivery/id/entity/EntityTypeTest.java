package com.fooddelivery.id.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link EntityType}, without Spring.
 */
class EntityTypeTest {

    // Codes are already written into stored IDs, so they must never change
    @Test
    void codesAreStable() {
        assertThat(Arrays.stream(EntityType.values()).map(EntityType::getCode))
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
    }

    // IdUtils writes the code as one digit of the ID
    @Test
    void codesAreUniqueSingleDigits() {
        List<Integer> codes = Arrays.stream(EntityType.values()).map(EntityType::getCode).toList();

        assertThat(codes).doesNotHaveDuplicates().allSatisfy(code -> assertThat(code).isBetween(1, 9));
    }

    @ParameterizedTest
    @EnumSource(EntityType.class)
    void fromCodeReturnsTheTypeOfEveryCode(EntityType type) {
        assertThat(EntityType.fromCode(type.getCode())).isSameAs(type);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 9, -1})
    void fromCodeRejectsUnknownCodes(int code) {
        assertThatThrownBy(() -> EntityType.fromCode(code)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @EnumSource(EntityType.class)
    void fromNameAcceptsTheEnumNameEnglishNameAndVietnameseName(EntityType type) {
        assertThat(EntityType.fromName(type.name())).isSameAs(type);
        assertThat(EntityType.fromName(type.getDisplayName())).isSameAs(type);
        assertThat(EntityType.fromName(type.getVietnameseName())).isSameAs(type);
    }

    @ParameterizedTest
    @ValueSource(strings = {"order", "oRdEr", "  ORDER ", "đơn hàng", "\tĐƠN HÀNG\n"})
    void fromNameIgnoresCaseAndSurroundingWhitespace(String name) {
        assertThat(EntityType.fromName(name)).isSameAs(EntityType.ORDER);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "Invoice", "Don hang"})
    void fromNameRejectsBlankAndUnknownNames(String name) {
        assertThatThrownBy(() -> EntityType.fromName(name)).isInstanceOf(IllegalArgumentException.class);
    }
}
