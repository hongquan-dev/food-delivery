package com.fooddelivery.notification.websocket;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.notification.config.WebSocketProperties;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;
import java.util.Set;

/**
 * Checks who opens the WebSocket at {@code /notification/ws}, at handshake time, after the {@code Origin} check of
 * {@code WebSocketConfig} and before the connection is upgraded.
 *
 * <p>The caller comes from the {@code X-User-Id} and {@code X-User-Role} headers that the gateway sets from the access
 * token, as for the REST APIs. A missing or malformed user answers 401, a role outside
 * {@code notification.ws.allowed-roles} answers 403; both without upgrading. Otherwise the user ID and role are put
 * in the session attributes under {@link #USER_ID} and {@link #ROLE} for {@code NotificationSocketHandler}.
 */
@Component
public class UserHandshakeInterceptor implements HandshakeInterceptor {
    private static final Logger log = LogManager.getLogger(UserHandshakeInterceptor.class);

    // Session attribute with the caller's user ID, a Long
    public static final String USER_ID = "userId";

    // Session attribute with the caller's UserRole
    public static final String ROLE = "role";

    private final Set<UserRole> allowedRoles;

    public UserHandshakeInterceptor(WebSocketProperties properties) {
        this.allowedRoles = properties.allowedRoles();
    }

    // false stops the handshake with the status set on the response: 401 without a valid user, 403 for another role
    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
                                   Map<String, Object> attributes) {
        Long userId = parseUserId(request.getHeaders().getFirst(ApiRequest.DEFAULT_USER_ID_HEADER));
        UserRole role = UserRole.fromName(request.getHeaders().getFirst(ApiRequest.DEFAULT_USER_ROLE_HEADER));
        if (userId == null || role == null) {
            log.info("[WS] Handshake refused, no valid user | userId={}, role={}", userId, role);
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        if (!allowedRoles.contains(role)) {
            log.info("[WS] Handshake refused, role not allowed | userId={}, role={}", userId, role);
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        }
        attributes.put(USER_ID, userId);
        attributes.put(ROLE, role);
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
                               Exception exception) {
    }

    // Positive user ID, null if absent or not a positive number
    private static Long parseUserId(String value) {
        if (value == null) {
            return null;
        }
        try {
            long id = Long.parseLong(value.trim());
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
