package com.fooddelivery.notification.websocket;

import com.fooddelivery.dto.auth.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Unit tests of {@link NotificationSocketHandler} with a real {@link SessionRegistry} (two connections per user),
 * mocked sessions carrying the attributes the handshake set, and a fixed {@link Clock}.
 */
class NotificationSocketHandlerTest {

    private static final long ADMIN_ID = 17939522301002L;
    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00Z");

    private final SessionRegistry registry = new SessionRegistry(WebSocketTestSupport.properties(2));
    private final NotificationSocketHandler handler = new NotificationSocketHandler(registry,
            WebSocketTestSupport.properties(2), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void openedConnectionIsRegisteredForItsUserAsASessionSafeForSeveralThreads() {
        WebSocketSession session = opened("a");

        SessionRegistry.Client client = registry.ofUser(ADMIN_ID).getFirst();
        assertThat(client.session()).isInstanceOf(ConcurrentWebSocketSessionDecorator.class);
        assertThat(client.session().getId()).isEqualTo(session.getId());
        assertThat(client.role()).isEqualTo(UserRole.ADMIN);
        assertThat(client.openedAt()).isEqualTo(NOW);
    }

    @Test
    void connectionBeyondTheLimitClosesTheOldestWithPolicyViolation() throws IOException {
        WebSocketSession oldest = opened("a");
        WebSocketSession second = opened("b");

        opened("c");

        verify(oldest).close(NotificationSocketHandler.TOO_MANY_CONNECTIONS);
        verify(second, never()).close(any());
        assertThat(registry.ofUser(ADMIN_ID)).extracting(client -> client.session().getId()).containsExactly("b", "c");
        assertThat(NotificationSocketHandler.TOO_MANY_CONNECTIONS.getCode()).isEqualTo(1008);
    }

    @Test
    void closedConnectionIsForgotten() {
        WebSocketSession session = opened("a");

        handler.afterConnectionClosed(session, CloseStatus.NORMAL);

        assertThat(registry.all()).isEmpty();
    }

    @Test
    void transportErrorForgetsTheConnection() {
        WebSocketSession session = opened("a");

        handler.handleTransportError(session, new IOException("connection reset"));

        assertThat(registry.all()).isEmpty();
    }

    // Session that passed the handshake as the admin, then opened
    private WebSocketSession opened(String id) {
        WebSocketSession session = WebSocketTestSupport.session(id);
        session.getAttributes().put(UserHandshakeInterceptor.USER_ID, ADMIN_ID);
        session.getAttributes().put(UserHandshakeInterceptor.ROLE, UserRole.ADMIN);
        handler.afterConnectionEstablished(session);
        return session;
    }
}
