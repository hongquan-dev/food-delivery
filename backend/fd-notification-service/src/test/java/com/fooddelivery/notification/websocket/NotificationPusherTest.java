package com.fooddelivery.notification.websocket;

import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.notification.common.model.Notification;
import com.fooddelivery.notification.common.model.NotificationType;
import com.fooddelivery.notification.event.NotificationCreated;
import com.fooddelivery.notification.event.ReadStateChanged;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Unit tests of {@link NotificationPusher} with a real {@link SessionRegistry} of mocked sessions: who receives each
 * message, its JSON as a client reads it, and a failing connection that neither stops the others nor throws.
 */
class NotificationPusherTest {

    private static final long ADMIN_1 = 1001L;
    private static final long ADMIN_2 = 1002L;
    private static final long OWNER = 1003L;
    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00Z");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final SessionRegistry registry = new SessionRegistry(WebSocketTestSupport.properties(5));
    private final NotificationPusher pusher = new NotificationPusher(registry, JSON);

    private final WebSocketSession admin1 = open("a1", ADMIN_1, UserRole.ADMIN);
    private final WebSocketSession admin2 = open("a2", ADMIN_2, UserRole.ADMIN);
    private final WebSocketSession owner = open("o", OWNER, UserRole.RESTAURANT_OWNER);

    @Test
    void notificationForARoleGoesToEveryConnectionOfThatRole() throws IOException {
        pusher.onNotificationCreated(new NotificationCreated(notification(UserRole.ADMIN, null)));

        JsonNode message = sentTo(admin1);
        assertThat(message.get("type").asString()).isEqualTo("NOTIFICATION_CREATED");
        assertThat(message.get("notification").get("id").asLong()).isEqualTo(17939522308001L);
        assertThat(message.get("notification").get("data").get("restaurantName").asString()).isEqualTo("Phở Hà Nội");
        assertThat(message.get("notification").get("createdAt").asString()).isEqualTo("2026-12-21T03:00:00Z");
        assertThat(message.get("notification").get("readAt").isNull()).isTrue();
        sentTo(admin2);
        verify(owner, never()).sendMessage(any());
    }

    @Test
    void notificationForOneUserGoesToThatUserOnly() throws IOException {
        pusher.onNotificationCreated(new NotificationCreated(notification(null, ADMIN_2)));

        sentTo(admin2);
        verify(admin1, never()).sendMessage(any());
        verify(owner, never()).sendMessage(any());
    }

    @Test
    void readStateChangeGoesToEveryConnectionOfThatUserWithTheTypeOnly() throws IOException {
        WebSocketSession otherTab = open("a1-tab2", ADMIN_1, UserRole.ADMIN);

        pusher.onReadStateChanged(new ReadStateChanged(ADMIN_1));

        assertThat(sentTo(admin1).properties()).extracting(entry -> entry.getKey()).containsExactly("type");
        assertThat(sentTo(otherTab).get("type").asString()).isEqualTo("READ_STATE_CHANGED");
        verify(admin2, never()).sendMessage(any());
    }

    @Test
    void failingConnectionIsClosedAndTheOthersStillReceive() throws IOException {
        doThrow(new IOException("broken pipe")).when(admin1).sendMessage(any());

        assertThatCode(() -> pusher.onNotificationCreated(new NotificationCreated(notification(UserRole.ADMIN, null))))
                .doesNotThrowAnyException();

        sentTo(admin2);
        verify(admin1).close(CloseStatus.SESSION_NOT_RELIABLE);
        assertThat(registry.ofRole(UserRole.ADMIN)).extracting(client -> client.session()).containsExactly(admin2);
    }

    @Test
    void noOpenConnectionSendsNothing() {
        assertThatCode(() -> pusher.onReadStateChanged(new ReadStateChanged(42L))).doesNotThrowAnyException();
    }

    // The JSON of the single text message the session received
    private static JsonNode sentTo(WebSocketSession session) throws IOException {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<WebSocketMessage<?>> captor = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(session).sendMessage(captor.capture());
        assertThat(captor.getValue()).isInstanceOf(TextMessage.class);
        return JSON.readTree(((TextMessage) captor.getValue()).getPayload());
    }

    // Registered directly: the registry is what the pusher reads, the decorator is the handler's concern
    private WebSocketSession open(String id, long userId, UserRole role) {
        WebSocketSession session = WebSocketTestSupport.session(id);
        registry.register(new SessionRegistry.Client(session, userId, role, NOW));
        return session;
    }

    // Exactly one of role and userId is set, as the database requires
    private static Notification notification(UserRole role, Long userId) {
        return new Notification(17939522308001L, NotificationType.RESTAURANT_SUBMITTED, role, userId,
                "{\"restaurantName\": \"Phở Hà Nội\"}", UUID.randomUUID(), NOW);
    }
}
