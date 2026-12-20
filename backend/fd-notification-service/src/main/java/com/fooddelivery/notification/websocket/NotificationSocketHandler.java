package com.fooddelivery.notification.websocket;

import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.notification.config.WebSocketProperties;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.time.Clock;
import java.util.List;

/**
 * Handler of the WebSocket at {@code /notification/ws}, called by the server when a connection opens or closes,
 * after {@link UserHandshakeInterceptor} accepted the handshake.
 *
 * <p>An opened connection is wrapped in a {@code ConcurrentWebSocketSessionDecorator}, so several threads may send to
 * it, with {@code notification.ws.send-time-limit} and {@code send-buffer-size} closing a connection too slow to keep
 * up; then it is registered in {@link SessionRegistry}. When the user already has the maximum number of connections,
 * the oldest is closed with {@code 1008}. The socket only goes from server to client: messages the client sends are
 * ignored (the no-op defaults of {@link AbstractWebSocketHandler}).
 */
@Component
public class NotificationSocketHandler extends AbstractWebSocketHandler {
    private static final Logger log = LogManager.getLogger(NotificationSocketHandler.class);

    // Sent to the oldest connection of a user who opened one more than notification.ws.max-sessions-per-user
    static final CloseStatus TOO_MANY_CONNECTIONS = CloseStatus.POLICY_VIOLATION.withReason("Too many connections");

    private final SessionRegistry registry;
    private final WebSocketProperties properties;
    private final Clock clock;

    public NotificationSocketHandler(SessionRegistry registry, WebSocketProperties properties, Clock clock) {
        this.registry = registry;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        long userId = (Long) session.getAttributes().get(UserHandshakeInterceptor.USER_ID);
        UserRole role = (UserRole) session.getAttributes().get(UserHandshakeInterceptor.ROLE);
        WebSocketSession concurrent = new ConcurrentWebSocketSessionDecorator(session,
                (int) properties.sendTimeLimit().toMillis(), (int) properties.sendBufferSize().toBytes());

        List<SessionRegistry.Client> evicted = registry.register(
                new SessionRegistry.Client(concurrent, userId, role, clock.instant()));
        log.info("[WS] Opened session {} | userId={}, role={}", session.getId(), userId, role);
        for (SessionRegistry.Client oldest : evicted) {
            log.info("[WS] Closing session {} of user {}: too many connections", oldest.session().getId(), userId);
            registry.close(oldest, TOO_MANY_CONNECTIONS);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        registry.remove(session.getId());
        log.info("[WS] Closed session {} | status={}", session.getId(), status);
    }

    // The server closes the connection after a transport error; it is forgotten now so nothing more is sent to it.
    // Logged at INFO: it is mostly a client gone without a close frame (tab closed, network lost), an EOFException
    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        registry.remove(session.getId());
        log.info("[WS] Transport error on session {}: {}", session.getId(), exception.toString());
    }
}
