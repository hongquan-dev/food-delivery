package com.fooddelivery.notification.websocket;

import com.fooddelivery.dto.auth.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Unit tests of {@link SessionRegistry} with mocked sessions and a limit of two connections per user: lookups by role
 * and user, the oldest connections returned beyond the limit, removal and closing.
 */
class SessionRegistryTest {

    private static final long ADMIN_1 = 1001L;
    private static final long ADMIN_2 = 1002L;
    private static final long OWNER = 1003L;
    private static final Instant T0 = Instant.parse("2026-12-21T03:00:00Z");

    private final SessionRegistry registry = new SessionRegistry(WebSocketTestSupport.properties(2));

    @Test
    void connectionsAreFoundByRoleAndByUser() {
        SessionRegistry.Client admin1 = client("a", ADMIN_1, UserRole.ADMIN, 0);
        SessionRegistry.Client admin2 = client("b", ADMIN_2, UserRole.ADMIN, 1);
        SessionRegistry.Client owner = client("c", OWNER, UserRole.RESTAURANT_OWNER, 2);
        List.of(admin1, admin2, owner).forEach(registry::register);

        assertThat(registry.ofRole(UserRole.ADMIN)).containsExactly(admin1, admin2);
        assertThat(registry.ofUser(ADMIN_2)).containsExactly(admin2);
        assertThat(registry.ofRole(UserRole.CUSTOMER)).isEmpty();
        assertThat(registry.all()).containsExactly(admin1, admin2, owner);
    }

    @Test
    void withinTheLimitNothingIsEvicted() {
        assertThat(registry.register(client("a", ADMIN_1, UserRole.ADMIN, 0))).isEmpty();
        assertThat(registry.register(client("b", ADMIN_1, UserRole.ADMIN, 1))).isEmpty();
    }

    @Test
    void oneMoreThanTheLimitEvictsTheOldestOfThatUserOnly() {
        SessionRegistry.Client oldest = client("a", ADMIN_1, UserRole.ADMIN, 0);
        SessionRegistry.Client second = client("b", ADMIN_1, UserRole.ADMIN, 1);
        SessionRegistry.Client other = client("x", ADMIN_2, UserRole.ADMIN, 2);
        SessionRegistry.Client third = client("c", ADMIN_1, UserRole.ADMIN, 3);
        List.of(oldest, second, other).forEach(registry::register);

        List<SessionRegistry.Client> evicted = registry.register(third);

        assertThat(evicted).containsExactly(oldest);
        assertThat(registry.ofUser(ADMIN_1)).containsExactly(second, third);
        assertThat(registry.ofUser(ADMIN_2)).containsExactly(other);
    }

    @Test
    void removedConnectionIsNoLongerFound() {
        registry.register(client("a", ADMIN_1, UserRole.ADMIN, 0));

        assertThat(registry.remove("a")).isTrue();
        assertThat(registry.remove("a")).isFalse();
        assertThat(registry.all()).isEmpty();
    }

    @Test
    void closeForgetsTheConnectionAndClosesItWithTheStatus() throws IOException {
        SessionRegistry.Client client = client("a", ADMIN_1, UserRole.ADMIN, 0);
        registry.register(client);

        registry.close(client, CloseStatus.POLICY_VIOLATION);

        assertThat(registry.all()).isEmpty();
        verify(client.session()).close(CloseStatus.POLICY_VIOLATION);
    }

    @Test
    void closeThatFailsIsOnlyLogged() throws IOException {
        SessionRegistry.Client client = client("a", ADMIN_1, UserRole.ADMIN, 0);
        registry.register(client);
        doThrow(new IOException("broken pipe")).when(client.session()).close(CloseStatus.POLICY_VIOLATION);

        assertThatCode(() -> registry.close(client, CloseStatus.POLICY_VIOLATION)).doesNotThrowAnyException();
        assertThat(registry.all()).isEmpty();
    }

    // Connection opened secondsAfterT0 seconds after T0
    private static SessionRegistry.Client client(String id, long userId, UserRole role, int secondsAfterT0) {
        WebSocketSession session = WebSocketTestSupport.session(id);
        return new SessionRegistry.Client(session, userId, role, T0.plusSeconds(secondsAfterT0));
    }
}
