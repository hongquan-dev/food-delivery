package com.fooddelivery.notification.websocket;

import com.fooddelivery.dto.auth.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Unit tests of {@link SocketHeartbeat} with a fixed {@link Clock} and a real {@link SessionRegistry} of mocked
 * sessions: connections within their lifetime are pinged, the others closed with {@code 4001}, and a failed ping
 * closes only that connection.
 */
class SocketHeartbeatTest {

    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00Z");

    private final SessionRegistry registry = new SessionRegistry(WebSocketTestSupport.properties(5));
    private final SocketHeartbeat heartbeat = new SocketHeartbeat(registry, WebSocketTestSupport.properties(5),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void connectionWithinItsLifetimeIsPinged() throws IOException {
        WebSocketSession session = open("a", NOW.minus(WebSocketTestSupport.MAX_LIFETIME).plusSeconds(1));

        heartbeat.beat();

        verify(session).sendMessage(isA(PingMessage.class));
        verify(session, never()).close(any());
        assertThat(registry.all()).hasSize(1);
    }

    @Test
    void connectionAtTheEndOfItsLifetimeIsClosedWith4001() throws IOException {
        WebSocketSession session = open("a", NOW.minus(WebSocketTestSupport.MAX_LIFETIME));

        heartbeat.beat();

        verify(session).close(SocketHeartbeat.EXPIRED);
        verify(session, never()).sendMessage(any());
        assertThat(registry.all()).isEmpty();
        assertThat(SocketHeartbeat.EXPIRED.getCode()).isEqualTo(4001);
    }

    @Test
    void failedPingClosesOnlyThatConnection() throws IOException {
        WebSocketSession broken = open("a", NOW);
        WebSocketSession healthy = open("b", NOW);
        doThrow(new IOException("broken pipe")).when(broken).sendMessage(any());

        heartbeat.beat();

        verify(broken).close(CloseStatus.SESSION_NOT_RELIABLE);
        verify(healthy).sendMessage(isA(PingMessage.class));
        assertThat(registry.all()).extracting(client -> client.session()).containsExactly(healthy);
    }

    private WebSocketSession open(String id, Instant openedAt) {
        WebSocketSession session = WebSocketTestSupport.session(id);
        registry.register(new SessionRegistry.Client(session, 1001L, UserRole.ADMIN, openedAt));
        return session;
    }
}
