package com.fooddelivery.notification.controller;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.notification.dto.NotificationDto;
import com.fooddelivery.notification.dto.NotificationPage;
import com.fooddelivery.notification.dto.UnreadCountDto;
import com.fooddelivery.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link NotificationController} with a mocked {@link NotificationService}: each endpoint takes the
 * caller from the user headers, the parameters from the query or the path, calls the service and answers 200. The
 * rules of the validator and the service are tested elsewhere.
 */
class NotificationControllerTest {

    private static final long ADMIN_ID = 17939522301002L;
    private static final long NOTIFICATION_ID = 17939522308001L;
    private static final NotificationDto NOTIFICATION = new NotificationDto(NOTIFICATION_ID, "RESTAURANT_SUBMITTED",
            Map.of("restaurantName", "Phở Hà Nội"), Instant.parse("2026-12-21T03:00:00Z"), null);
    private static final NotificationPage PAGE = new NotificationPage(List.of(NOTIFICATION), null);

    private final NotificationService notificationService = mock(NotificationService.class);
    private final NotificationController controller = new NotificationController(notificationService);

    @Test
    void listWithoutParametersAsksForTheFirstPageOfTheDefaultSize() {
        when(notificationService.list(ADMIN_ID, UserRole.ADMIN, null, NotificationPage.DEFAULT_SIZE, false))
                .thenReturn(PAGE);

        ResponseEntity<ApiResponse<NotificationPage>> response = controller.list(request("GET", Map.of(), null));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().data()).isEqualTo(PAGE);
    }

    @Test
    void listPassesTheQueryParameters() {
        when(notificationService.list(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID, 5, true)).thenReturn(PAGE);

        ResponseEntity<ApiResponse<NotificationPage>> response = controller.list(request("GET",
                Map.of("before", String.valueOf(NOTIFICATION_ID), "size", "5", "unreadOnly", "true"), null));

        assertThat(response.getBody().data()).isEqualTo(PAGE);
    }

    @Test
    void unreadCountIsTheCallers() {
        when(notificationService.countUnread(ADMIN_ID, UserRole.ADMIN)).thenReturn(new UnreadCountDto(3));

        ResponseEntity<ApiResponse<UnreadCountDto>> response =
                controller.unreadCount(request("GET", Map.of(), null));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().data().count()).isEqualTo(3);
    }

    @Test
    void getPassesTheCallerAndTheNotification() {
        when(notificationService.get(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID)).thenReturn(NOTIFICATION);

        assertOk(controller.get(request("GET", Map.of(), NOTIFICATION_ID)));
    }

    @Test
    void markReadPassesTheCallerAndTheNotification() {
        when(notificationService.markRead(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID)).thenReturn(NOTIFICATION);

        assertOk(controller.markRead(request("POST", Map.of(), NOTIFICATION_ID)));
    }

    @Test
    void markUnreadPassesTheCallerAndTheNotification() {
        when(notificationService.markUnread(ADMIN_ID, UserRole.ADMIN, NOTIFICATION_ID)).thenReturn(NOTIFICATION);

        assertOk(controller.markUnread(request("POST", Map.of(), NOTIFICATION_ID)));
    }

    @Test
    void markAllReadReturnsTheUnreadCountAfterwards() {
        when(notificationService.markAllRead(ADMIN_ID, UserRole.ADMIN)).thenReturn(new UnreadCountDto(0));

        ResponseEntity<ApiResponse<UnreadCountDto>> response =
                controller.markAllRead(request("POST", Map.of(), null));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().data().count()).isZero();
    }

    private static void assertOk(ResponseEntity<ApiResponse<NotificationDto>> response) {
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().data()).isEqualTo(NOTIFICATION);
    }

    // Request of the admin as the gateway forwards it; id null for the APIs without {id}
    private static ApiRequest request(String method, Map<String, String> params, Long id) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest(method, "/notification/notifications");
        servletRequest.addHeader("X-User-Id", String.valueOf(ADMIN_ID));
        servletRequest.addHeader("X-User-Role", "ADMIN");
        params.forEach(servletRequest::addParameter);
        return new ApiRequest(servletRequest, id == null ? Map.of() : Map.of("id", String.valueOf(id)), "");
    }
}
