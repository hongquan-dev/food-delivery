package com.fooddelivery.notification.validation;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.dto.response.FieldErrorDetail;
import com.fooddelivery.notification.dto.NotificationPage;
import com.fooddelivery.web.exception.BusinessException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Validators of the APIs in {@code NotificationController}, called by the API flow at request time, after the role
 * check and before the controller.
 *
 * <p>Only checks the input itself (query parameters, notification ID) and never queries the database; whether the
 * notification exists and whether the caller sees it belong to {@code NotificationService}.
 */
@Component
public class NotificationValidator {
    private static final Logger log = LogManager.getLogger(NotificationValidator.class);

    /**
     * Validator of {@code GET /notification/notifications}, whose query parameters are all optional:
     * <ul>
     *   <li>{@code size}: a whole number from 1 to {@link NotificationPage#MAX_SIZE}, e.g. {@code 20}</li>
     *   <li>{@code before}: a positive number, the {@code nextCursor} of the previous page</li>
     *   <li>{@code unreadOnly}: exactly {@code true} or {@code false}</li>
     * </ul>
     *
     * <p>Throws {@code BusinessException} 400 {@code INVALID_QUERY_PARAMETERS} with one field error per invalid
     * parameter otherwise; a parameter present but empty (e.g. {@code ?size=}) is invalid.
     *
     * @param request the request
     */
    public void validateList(ApiRequest request) {
        String size = request.getParam("size").asString();
        String before = request.getParam("before").asString();
        String unreadOnly = request.getParam("unreadOnly").asString();
        log.info("[VALIDATE] [{}] {} | userId={}, size={}, before={}, unreadOnly={}", request.getMethod(),
                request.getPath(), request.getUserId(), size, before, unreadOnly);

        List<FieldErrorDetail> errors = new ArrayList<>();
        Integer sizeValue = request.getParam("size").asInt();
        if (size != null && (sizeValue == null || sizeValue < 1 || sizeValue > NotificationPage.MAX_SIZE)) {
            errors.add(new FieldErrorDetail("size", "Size must be a number from 1 to " + NotificationPage.MAX_SIZE));
        }
        Long beforeValue = request.getParam("before").asLong();
        if (before != null && (beforeValue == null || beforeValue <= 0)) {
            errors.add(new FieldErrorDetail("before", "Cursor must be a positive number"));
        }
        if (unreadOnly != null && !unreadOnly.equals("true") && !unreadOnly.equals("false")) {
            errors.add(new FieldErrorDetail("unreadOnly", "unreadOnly must be true or false"));
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(ApiStatus.BAD_REQUEST, "INVALID_QUERY_PARAMETERS",
                    "Query parameters are invalid", errors);
        }
    }

    /**
     * Validator of the APIs on one notification, {@code GET /notification/notifications/{id}} and
     * {@code POST .../{id}/read}, {@code .../{id}/unread}: the {@code {id}} path variable must be a positive number.
     *
     * <p>Throws {@code BusinessException} 400 {@code INVALID_NOTIFICATION_ID} with a field error on {@code id}
     * otherwise.
     *
     * @param request the request
     */
    public void validateId(ApiRequest request) {
        // A path such as /notification/notifications/abc still matches the route, so the ID is checked here
        Long id = request.getPathVariable("id").asLong();
        log.info("[VALIDATE] [{}] {} | userId={}, notificationId={}", request.getMethod(), request.getPath(),
                request.getUserId(), id);
        if (id == null || id <= 0) {
            throw new BusinessException(ApiStatus.BAD_REQUEST, "INVALID_NOTIFICATION_ID", "Notification ID is invalid",
                    List.of(new FieldErrorDetail("id", "Notification ID must be a positive number")));
        }
    }
}
