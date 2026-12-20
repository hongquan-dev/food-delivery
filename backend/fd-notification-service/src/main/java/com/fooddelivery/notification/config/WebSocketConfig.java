package com.fooddelivery.notification.config;

import com.fooddelivery.notification.websocket.NotificationSocketHandler;
import com.fooddelivery.notification.websocket.UserHandshakeInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * Plain WebSocket (no STOMP, no SockJS) at {@value #PATH}, where admins receive new notifications.
 *
 * <p>Handshake order: the {@code Origin} header must be one of {@code notification.ws.allowed-origins} (else 403;
 * a request without {@code Origin}, i.e. not from a browser, is let through), then {@link UserHandshakeInterceptor}
 * checks the user and role from the gateway's headers, then {@link NotificationSocketHandler} takes the connection.
 * The path is in {@code api-flow.exclude-paths}: it is not an API of {@code api-routes.xml}.
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    public static final String PATH = "/notification/ws";

    private final NotificationSocketHandler handler;
    private final UserHandshakeInterceptor userHandshakeInterceptor;
    private final WebSocketProperties properties;

    public WebSocketConfig(NotificationSocketHandler handler, UserHandshakeInterceptor userHandshakeInterceptor,
                           WebSocketProperties properties) {
        this.handler = handler;
        this.userHandshakeInterceptor = userHandshakeInterceptor;
        this.properties = properties;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, PATH)
                .addInterceptors(userHandshakeInterceptor)
                .setAllowedOrigins(properties.allowedOrigins().toArray(String[]::new));
    }
}
