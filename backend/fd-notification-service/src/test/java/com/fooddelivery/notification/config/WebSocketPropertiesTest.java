package com.fooddelivery.notification.config;

import com.fooddelivery.dto.auth.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link WebSocketProperties}: the defaults and bound values, bound from a map of
 * {@code notification.ws.*} properties by Spring Boot's {@link Binder} as at startup, and the checks of the compact
 * constructor, called directly.
 */
class WebSocketPropertiesTest {

    private static final List<String> ORIGINS = List.of("http://localhost:5173");
    private static final Duration SECOND = Duration.ofSeconds(1);
    private static final DataSize KB = DataSize.ofKilobytes(1);

    @Test
    void defaultsApplyWhenOnlyTheOriginsAreBound() {
        WebSocketProperties properties = bind(Map.of("notification.ws.allowed-origins", "http://localhost:5173"));

        assertThat(properties.allowedOrigins()).containsExactly("http://localhost:5173");
        assertThat(properties.allowedRoles()).containsExactly(UserRole.ADMIN);
        assertThat(properties.pingInterval()).isEqualTo(Duration.ofSeconds(25));
        assertThat(properties.maxLifetime()).isEqualTo(Duration.ofMinutes(15));
        assertThat(properties.maxSessionsPerUser()).isEqualTo(5);
        assertThat(properties.sendTimeLimit()).isEqualTo(Duration.ofSeconds(10));
        assertThat(properties.sendBufferSize()).isEqualTo(DataSize.ofKilobytes(512));
    }

    @Test
    void listsAreBoundFromCommaSeparatedValuesAndTrimmed() {
        WebSocketProperties properties = bind(Map.of(
                "notification.ws.allowed-origins", "http://localhost:5173, http://localhost:8000",
                "notification.ws.allowed-roles", "ADMIN,RESTAURANT_OWNER",
                "notification.ws.max-lifetime", "1m"));

        assertThat(properties.allowedOrigins()).containsExactly("http://localhost:5173", "http://localhost:8000");
        assertThat(properties.allowedRoles()).containsExactlyInAnyOrder(UserRole.ADMIN, UserRole.RESTAURANT_OWNER);
        assertThat(properties.maxLifetime()).isEqualTo(Duration.ofMinutes(1));
    }

    @Test
    void missingOriginsAreRejected() {
        assertThatThrownBy(() -> bind(Map.of()))
                .hasRootCauseMessage("notification.ws.allowed-origins must be set");
    }

    // Origin headers carry no path, so these would never match, and "*" would allow every site
    @ParameterizedTest
    @ValueSource(strings = {"*", "localhost:5173", "http://localhost:5173/", "ftp://localhost", "http://localhost/app"})
    void malformedOriginIsRejected(String origin) {
        assertThatThrownBy(() -> properties(List.of(origin), Set.of(UserRole.ADMIN), SECOND, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be scheme://host[:port]");
    }

    @Test
    void noRoleIsRejected() {
        assertThatThrownBy(() -> properties(ORIGINS, Set.of(), SECOND, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("notification.ws.allowed-roles");
    }

    @Test
    void nonPositiveDurationIsRejected() {
        assertThatThrownBy(() -> properties(ORIGINS, Set.of(UserRole.ADMIN), Duration.ZERO, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("notification.ws.ping-interval must be a positive duration");
    }

    @Test
    void fewerThanOneSessionPerUserIsRejected() {
        assertThatThrownBy(() -> properties(ORIGINS, Set.of(UserRole.ADMIN), SECOND, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("notification.ws.max-sessions-per-user must be at least 1");
    }

    @Test
    void emptySendBufferIsRejected() {
        assertThatThrownBy(() -> new WebSocketProperties(ORIGINS, Set.of(UserRole.ADMIN), SECOND, SECOND, 5, SECOND,
                DataSize.ofBytes(0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("notification.ws.send-buffer-size");
    }

    private static WebSocketProperties properties(List<String> origins, Set<UserRole> roles, Duration pingInterval,
                                                  int maxSessions) {
        return new WebSocketProperties(origins, roles, pingInterval, Duration.ofMinutes(15), maxSessions, SECOND, KB);
    }

    private static WebSocketProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("notification.ws", WebSocketProperties.class);
    }
}
