package com.fooddelivery.notification.websocket;

import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.notification.config.WebSocketProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.web.socket.WebSocketSession;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Shared fixtures of the WebSocket tests: settings with a given connection limit, and mocked sessions that only know
 * their ID and attributes.
 */
final class WebSocketTestSupport {

    static final Duration MAX_LIFETIME = Duration.ofMinutes(15);

    private WebSocketTestSupport() {}

    // Default settings of application.properties, with maxSessionsPerUser connections per user
    static WebSocketProperties properties(int maxSessionsPerUser) {
        return new WebSocketProperties(List.of("http://localhost:5173"), Set.of(UserRole.ADMIN),
                Duration.ofSeconds(25), MAX_LIFETIME, maxSessionsPerUser, Duration.ofSeconds(10),
                DataSize.ofKilobytes(512));
    }

    // Open session with this ID and an empty, writable attribute map
    static WebSocketSession session(String id) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        when(session.getAttributes()).thenReturn(new HashMap<>());
        return session;
    }
}
