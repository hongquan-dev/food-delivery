package com.fooddelivery.notification.config;

import com.fooddelivery.dto.auth.UserRole;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * Settings of the WebSocket at {@code /notification/ws}, bound at startup from the {@code notification.ws.*}
 * properties of {@code application.properties}, where each property is described. Used by {@code WebSocketConfig}
 * (origins), {@code UserHandshakeInterceptor} (roles), {@code NotificationSocketHandler} (send limits),
 * {@code SessionRegistry} (connections per user) and {@code SocketHeartbeat} (ping, lifetime; its schedule reads
 * {@code notification.ws.ping-interval} directly).
 *
 * <p>Checked when bound: no origin or a malformed one, no role, a non-positive duration or size, or fewer than one
 * connection per user throws, so the application refuses to start. Immutable.
 *
 * @param allowedOrigins     origins a browser may open the socket from, exactly {@code scheme://host[:port]}, e.g.
 *                           {@code http://localhost:5173}; others get 403 at the handshake
 * @param allowedRoles       roles that may open the socket (default {@code ADMIN}); others get 403
 * @param pingInterval       time between two pings to each connection, below the 60s idle timeout of nginx
 *                           (default 25s)
 * @param maxLifetime        a connection is closed with {@code 4001} after this long, as long as the access token it
 *                           opened with, so the client reconnects with a fresh one (default 15m)
 * @param maxSessionsPerUser connections one user may keep open, e.g. tabs; one more closes the oldest with
 *                           {@code 1008} (default 5)
 * @param sendTimeLimit      longest time one send may block before the connection is closed (default 10s)
 * @param sendBufferSize     size of the messages that may wait for a slow connection, beyond which it is closed
 *                           (default 512KB)
 */
@ConfigurationProperties(prefix = "notification.ws")
public record WebSocketProperties(List<String> allowedOrigins,
                                  @DefaultValue("ADMIN") Set<UserRole> allowedRoles,
                                  @DefaultValue("25s") Duration pingInterval,
                                  @DefaultValue("15m") Duration maxLifetime,
                                  @DefaultValue("5") int maxSessionsPerUser,
                                  @DefaultValue("10s") Duration sendTimeLimit,
                                  @DefaultValue("512KB") DataSize sendBufferSize) {

    public WebSocketProperties {
        if (allowedOrigins == null || allowedOrigins.isEmpty()) {
            throw new IllegalArgumentException("notification.ws.allowed-origins must be set");
        }
        allowedOrigins = allowedOrigins.stream().map(String::trim).toList();
        allowedOrigins.forEach(WebSocketProperties::checkOrigin);
        if (allowedRoles == null || allowedRoles.isEmpty()) {
            throw new IllegalArgumentException("notification.ws.allowed-roles must name at least one role");
        }
        allowedRoles = Set.copyOf(allowedRoles);
        requirePositive("notification.ws.ping-interval", pingInterval, "25s");
        requirePositive("notification.ws.max-lifetime", maxLifetime, "15m");
        requirePositive("notification.ws.send-time-limit", sendTimeLimit, "10s");
        if (maxSessionsPerUser < 1) {
            throw new IllegalArgumentException(
                    "notification.ws.max-sessions-per-user must be at least 1, got " + maxSessionsPerUser);
        }
        if (sendBufferSize == null || sendBufferSize.toBytes() <= 0 || sendBufferSize.toBytes() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("notification.ws.send-buffer-size must be a positive size, e.g. 512KB");
        }
    }

    // An Origin header is exactly scheme://host[:port], so anything else (trailing slash, path, "*") would never match
    // or would allow every site
    private static void checkOrigin(String origin) {
        String error = "notification.ws.allowed-origins: '" + origin
                + "' must be scheme://host[:port], e.g. http://localhost:5173";
        URI uri;
        try {
            uri = URI.create(origin);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(error);
        }
        boolean httpScheme = "http".equals(uri.getScheme()) || "https".equals(uri.getScheme());
        boolean noPath = uri.getRawPath() == null || uri.getRawPath().isEmpty();
        if (!httpScheme || uri.getHost() == null || !noPath || uri.getRawQuery() != null || uri.getRawFragment() != null
                || uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException(error);
        }
    }

    // Throws when the duration is null, zero or negative; example is shown in the message
    private static void requirePositive(String name, Duration value, String example) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(name + " must be a positive duration, e.g. " + example);
        }
    }
}
