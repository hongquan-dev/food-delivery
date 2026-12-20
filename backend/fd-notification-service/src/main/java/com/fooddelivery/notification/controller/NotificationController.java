package com.fooddelivery.notification.controller;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.notification.dto.NotificationDto;
import com.fooddelivery.notification.dto.NotificationPage;
import com.fooddelivery.notification.dto.UnreadCountDto;
import com.fooddelivery.notification.service.NotificationService;
import com.fooddelivery.web.handler.ResponseHandler;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * APIs of the notification service, under {@code /notification}: the health check, and the caller's notifications
 * under {@code /notification/notifications} (list, unread count, detail, read, unread, read all). Those routes have
 * {@code <roles>ADMIN</roles>} in {@code api-routes.xml}, as admins are the only recipients so far.
 *
 * <p>Each method receives the same {@code ApiRequest} instance that the route's {@code NotificationValidator}
 * checked, so query parameters and the path ID are already valid here; the caller comes from {@code X-User-Id} and
 * {@code X-User-Role}. Whether the caller sees a notification is left to {@link NotificationService}, which answers
 * 404 {@code NOTIFICATION_NOT_FOUND}. Every API answers 200.
 */
@RestController
@RequestMapping("/notification")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    // Plain-text message while the service is up
    @GetMapping("/health")
    public String healthCheck() {
        return "Notification Service is running independently on port 8086!";
    }

    /**
     * {@code GET /notification/notifications?before=&size=&unreadOnly=}: one page of the caller's notifications,
     * newest first; {@code size} defaults to {@link NotificationPage#DEFAULT_SIZE}, no {@code before} is the first
     * page, {@code unreadOnly} defaults to {@code false}.
     *
     * <p>Flow: gateway {@code JwtAuth} -> {@code <roles>ADMIN</roles>} -> {@code NotificationValidator.validateList}
     * (parameters) -> this method -> {@link NotificationService#list}.
     */
    @GetMapping("/notifications")
    public ResponseEntity<ApiResponse<NotificationPage>> list(ApiRequest request) {
        Integer size = request.getParam("size").asInt();
        NotificationPage page = notificationService.list(userId(request), role(request),
                request.getParam("before").asLong(), size == null ? NotificationPage.DEFAULT_SIZE : size,
                "true".equals(request.getParam("unreadOnly").asString()));
        return ok(page);
    }

    /**
     * {@code GET /notification/notifications/unread-count}: number of the caller's unread notifications.
     *
     * <p>Flow: gateway {@code JwtAuth} -> {@code <roles>ADMIN</roles>} -> this method ->
     * {@link NotificationService#countUnread}.
     */
    @GetMapping("/notifications/unread-count")
    public ResponseEntity<ApiResponse<UnreadCountDto>> unreadCount(ApiRequest request) {
        return ok(notificationService.countUnread(userId(request), role(request)));
    }

    /**
     * {@code GET /notification/notifications/{id}}: one notification of the caller, without marking it read.
     *
     * <p>Flow: gateway {@code JwtAuth} -> {@code <roles>ADMIN</roles>} -> {@code NotificationValidator.validateId}
     * (ID) -> this method -> {@link NotificationService#get}.
     */
    @GetMapping("/notifications/{id}")
    public ResponseEntity<ApiResponse<NotificationDto>> get(ApiRequest request) {
        return ok(notificationService.get(userId(request), role(request), notificationId(request)));
    }

    /**
     * {@code POST /notification/notifications/{id}/read}: marks it read by the caller, no body; calling it again is
     * not an error.
     *
     * <p>Flow: as {@link #get}, then {@link NotificationService#markRead}.
     */
    @PostMapping("/notifications/{id}/read")
    public ResponseEntity<ApiResponse<NotificationDto>> markRead(ApiRequest request) {
        return ok(notificationService.markRead(userId(request), role(request), notificationId(request)));
    }

    /**
     * {@code POST /notification/notifications/{id}/unread}: marks it unread for the caller, no body.
     *
     * <p>Flow: as {@link #get}, then {@link NotificationService#markUnread}.
     */
    @PostMapping("/notifications/{id}/unread")
    public ResponseEntity<ApiResponse<NotificationDto>> markUnread(ApiRequest request) {
        return ok(notificationService.markUnread(userId(request), role(request), notificationId(request)));
    }

    /**
     * {@code POST /notification/notifications/read-all}: marks read every notification of the caller, no body, and
     * returns the unread count afterwards.
     *
     * <p>Flow: gateway {@code JwtAuth} -> {@code <roles>ADMIN</roles>} -> this method ->
     * {@link NotificationService#markAllRead}.
     */
    @PostMapping("/notifications/read-all")
    public ResponseEntity<ApiResponse<UnreadCountDto>> markAllRead(ApiRequest request) {
        return ok(notificationService.markAllRead(userId(request), role(request)));
    }

    // Never null: the role check rejected requests without a user, and the gateway writes a numeric ID
    private static long userId(ApiRequest request) {
        return request.getUserId().asLong();
    }

    // Never null: the role check only let through a role listed in <roles>
    private static UserRole role(ApiRequest request) {
        return UserRole.fromName(request.getUserRole().asString());
    }

    // Never null: the validator rejected a missing or non-numeric ID
    private static long notificationId(ApiRequest request) {
        return request.getPathVariable("id").asLong();
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T data) {
        return ResponseHandler.generateResponse(ApiStatus.OK, ApiResponse.success(data));
    }
}
