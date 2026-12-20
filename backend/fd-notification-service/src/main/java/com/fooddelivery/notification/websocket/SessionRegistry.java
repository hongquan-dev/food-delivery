package com.fooddelivery.notification.websocket;

import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.notification.config.WebSocketProperties;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Open WebSocket connections of this instance, by user and role, so {@code NotificationPusher} knows where to send a
 * message and {@code SocketHeartbeat} which connections to ping or close.
 *
 * <p>Keeps at most {@code notification.ws.max-sessions-per-user} connections per user: registering one more returns
 * the oldest ones, already removed, for the caller to close. Thread-safe: connections open and close on server threads
 * while messages are sent from the Kafka listener, the API and the scheduler; lookups return copies.
 */
@Component
public class SessionRegistry {
    private static final Logger log = LogManager.getLogger(SessionRegistry.class);

    /**
     * One open connection.
     *
     * @param session  the connection, safe to send to from several threads ({@code ConcurrentWebSocketSessionDecorator})
     * @param userId   {@code users.id} of the user who opened it
     * @param role     role of that user at the handshake
     * @param openedAt when it opened
     */
    public record Client(WebSocketSession session, long userId, UserRole role, Instant openedAt) {}

    private final int maxSessionsPerUser;

    // Key: session ID. Iteration order is the order connections registered, oldest first. Guarded by this
    private final Map<String, Client> clients = new LinkedHashMap<>();

    public SessionRegistry(WebSocketProperties properties) {
        this.maxSessionsPerUser = properties.maxSessionsPerUser();
    }

    /**
     * Adds a connection that just opened.
     *
     * @param client the connection and its user
     * @return the oldest connections of the same user beyond the limit, already removed; the caller closes them.
     *         Empty if the user is within the limit
     */
    public synchronized List<Client> register(Client client) {
        clients.put(client.session().getId(), client);
        List<Client> ofUser = ofUserUnsafe(client.userId());
        int excess = ofUser.size() - maxSessionsPerUser;
        if (excess <= 0) {
            return List.of();
        }
        List<Client> evicted = List.copyOf(ofUser.subList(0, excess));
        evicted.forEach(evictedClient -> clients.remove(evictedClient.session().getId()));
        return evicted;
    }

    /**
     * Forgets a connection, e.g. once it closed. Nothing happens if it is not registered.
     *
     * @param sessionId ID of the session, the same for the session and its decorator
     * @return {@code true} if it was registered
     */
    public synchronized boolean remove(String sessionId) {
        return clients.remove(sessionId) != null;
    }

    // Open connections of the users of this role, oldest first
    public synchronized List<Client> ofRole(UserRole role) {
        return clients.values().stream().filter(client -> client.role() == role).toList();
    }

    // Open connections of this user, oldest first
    public synchronized List<Client> ofUser(long userId) {
        return ofUserUnsafe(userId);
    }

    // Every open connection, oldest first
    public synchronized List<Client> all() {
        return new ArrayList<>(clients.values());
    }

    /**
     * Forgets a connection and closes it with this status. Closing outside the lock: it may wait for the network.
     * A failure to close is only logged, the connection is gone either way.
     *
     * @param client the connection
     * @param status close code and reason sent to the client, e.g. {@code 1008}
     */
    public void close(Client client, CloseStatus status) {
        remove(client.session().getId());
        try {
            client.session().close(status);
        } catch (Exception e) {
            log.warn("[WS] Closing session {} of user {} failed: {}", client.session().getId(), client.userId(),
                    e.toString());
        }
    }

    // Caller holds the lock
    private List<Client> ofUserUnsafe(long userId) {
        return clients.values().stream().filter(client -> client.userId() == userId).toList();
    }
}
