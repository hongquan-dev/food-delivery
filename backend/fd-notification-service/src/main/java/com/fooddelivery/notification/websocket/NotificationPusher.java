package com.fooddelivery.notification.websocket;

import com.fooddelivery.notification.common.model.Notification;
import com.fooddelivery.notification.dto.NotificationDto;
import com.fooddelivery.notification.event.NotificationCreated;
import com.fooddelivery.notification.event.ReadStateChanged;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * Pushes the changes of {@code NotificationService} to the open WebSocket connections, once their transaction has
 * committed, so nothing is sent for a change that was rolled back:
 * <ul>
 *   <li>{@link NotificationCreated} -> {@code NOTIFICATION_CREATED} to every connection of the recipient role, or of
 *       the recipient user</li>
 *   <li>{@link ReadStateChanged} -> {@code READ_STATE_CHANGED} to every connection of that user</li>
 * </ul>
 *
 * <p>Runs on the thread that committed (the Kafka listener or an API request) and never throws: the change is already
 * saved, and a user who misses a message reloads through REST when reconnecting. A connection a send fails on is
 * closed and forgotten; the others still get the message. The JSON is written by Spring's {@code JsonMapper}, so a
 * notification looks the same as in the REST responses.
 */
@Component
public class NotificationPusher {
    private static final Logger log = LogManager.getLogger(NotificationPusher.class);

    private final SessionRegistry registry;
    private final JsonMapper jsonMapper;

    public NotificationPusher(SessionRegistry registry, JsonMapper jsonMapper) {
        this.registry = registry;
        this.jsonMapper = jsonMapper;
    }

    // After commit of the transaction that saved the notification
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationCreated(NotificationCreated event) {
        try {
            Notification notification = event.notification();
            List<SessionRegistry.Client> recipients = notification.getRecipientRole() != null
                    ? registry.ofRole(notification.getRecipientRole())
                    : registry.ofUser(notification.getRecipientUserId());
            send(recipients, SocketMessage.created(NotificationDto.from(notification, null)));
        } catch (RuntimeException e) {
            log.error("[WS] Pushing notification {} failed", event.notification().getId(), e);
        }
    }

    // After commit of the transaction that changed the read state
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReadStateChanged(ReadStateChanged event) {
        try {
            send(registry.ofUser(event.userId()), SocketMessage.readStateChanged());
        } catch (RuntimeException e) {
            log.error("[WS] Pushing the read state of user {} failed", event.userId(), e);
        }
    }

    // Writes the JSON once and sends it to each connection; a failed connection is closed and does not stop the loop
    private void send(List<SessionRegistry.Client> recipients, SocketMessage message) {
        if (recipients.isEmpty()) {
            return;
        }
        TextMessage text = new TextMessage(jsonMapper.writeValueAsString(message));
        int sent = 0;
        for (SessionRegistry.Client client : recipients) {
            try {
                client.session().sendMessage(text);
                sent++;
            } catch (Exception e) {
                log.warn("[WS] Sending {} to session {} of user {} failed: {}", message.type(),
                        client.session().getId(), client.userId(), e.toString());
                registry.close(client, CloseStatus.SESSION_NOT_RELIABLE);
            }
        }
        log.info("[WS] Sent {} to {} of {} sessions", message.type(), sent, recipients.size());
    }
}
