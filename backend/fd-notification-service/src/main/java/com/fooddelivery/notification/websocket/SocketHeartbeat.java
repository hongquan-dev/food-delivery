package com.fooddelivery.notification.websocket;

import com.fooddelivery.notification.config.WebSocketProperties;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Keeps the WebSocket connections alive and short-lived, every {@code notification.ws.ping-interval} (default 25s).
 *
 * <p>Each run pings every connection, so proxies (nginx closes a connection idle for 60s) and the browser see traffic
 * and a dead connection fails a send. A connection open for {@code notification.ws.max-lifetime} or longer is closed
 * with {@code 4001} instead: the access token it was opened with has expired by then, and the client reconnects with
 * a fresh one. It is closed at the first run after that time, so up to one ping interval late. A connection a ping
 * fails on is closed and forgotten.
 */
@Component
public class SocketHeartbeat {
    private static final Logger log = LogManager.getLogger(SocketHeartbeat.class);

    // Application close code (4000-4999 are free for applications): the client reconnects after refreshing its token
    static final CloseStatus EXPIRED = new CloseStatus(4001, "Session expired");

    private final SessionRegistry registry;
    private final Duration maxLifetime;
    private final Clock clock;

    public SocketHeartbeat(SessionRegistry registry, WebSocketProperties properties, Clock clock) {
        this.registry = registry;
        this.maxLifetime = properties.maxLifetime();
        this.clock = clock;
    }

    // Pings the connections still within their lifetime, closes the others
    @Scheduled(fixedRateString = "${notification.ws.ping-interval:25s}",
            initialDelayString = "${notification.ws.ping-interval:25s}")
    public void beat() {
        Instant now = clock.instant();
        for (SessionRegistry.Client client : registry.all()) {
            if (!client.openedAt().plus(maxLifetime).isAfter(now)) {
                log.info("[WS] Closing session {} of user {}: open since {}", client.session().getId(),
                        client.userId(), client.openedAt());
                registry.close(client, EXPIRED);
                continue;
            }
            try {
                client.session().sendMessage(new PingMessage());
            } catch (Exception e) {
                log.warn("[WS] Ping to session {} of user {} failed: {}", client.session().getId(), client.userId(),
                        e.toString());
                registry.close(client, CloseStatus.SESSION_NOT_RELIABLE);
            }
        }
    }
}
