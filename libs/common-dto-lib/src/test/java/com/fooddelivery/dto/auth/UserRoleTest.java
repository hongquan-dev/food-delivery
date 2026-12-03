package com.fooddelivery.dto.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of {@link UserRole#fromName}: exact names give their role, anything else gives {@code null} instead of
 * throwing.
 */
class UserRoleTest {

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void exactNameGivesItsRole(UserRole role) {
        assertThat(UserRole.fromName(role.name())).isEqualTo(role);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "restaurant_owner", " ADMIN", "SHIPPER"})
    void otherNameGivesNull(String name) {
        assertThat(UserRole.fromName(name)).isNull();
    }

    @Test
    void nullGivesNull() {
        assertThat(UserRole.fromName(null)).isNull();
    }
}
