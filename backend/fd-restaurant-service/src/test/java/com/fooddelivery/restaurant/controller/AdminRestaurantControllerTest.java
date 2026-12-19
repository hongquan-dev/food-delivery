package com.fooddelivery.restaurant.controller;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.restaurant.common.model.RestaurantStatus;
import com.fooddelivery.restaurant.dto.RestaurantDto;
import com.fooddelivery.restaurant.service.RestaurantReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link AdminRestaurantController} with a mocked {@link RestaurantReviewService}: each endpoint takes
 * the admin from the user header, the restaurant from the path and the trimmed reason from the body, calls the service
 * and answers 200. The rules of the validator and the service are tested elsewhere.
 */
class AdminRestaurantControllerTest {

    private static final long ADMIN_ID = 17939522301002L;
    private static final long RESTAURANT_ID = 17939522302001L;
    private static final RestaurantDto RESTAURANT = new RestaurantDto(RESTAURANT_ID, 17939522301001L, "Phở Hà Nội",
            "12 Lý Thái Tổ", "+84912345678", null, "ACTIVE", null, LocalDateTime.parse("2026-12-18T08:00:00"),
            LocalDateTime.parse("2026-12-19T10:00:00"), LocalDateTime.parse("2026-12-18T08:00:00"));

    private final RestaurantReviewService reviewService = mock(RestaurantReviewService.class);
    private final AdminRestaurantController controller = new AdminRestaurantController(reviewService);

    @Test
    void listPassesTheStatusFilter() {
        when(reviewService.list(RestaurantStatus.PENDING)).thenReturn(List.of(RESTAURANT));
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/restaurant/admin/restaurants");
        servletRequest.addParameter("status", "PENDING");

        ResponseEntity<ApiResponse<List<RestaurantDto>>> response =
                controller.list(new ApiRequest(servletRequest, Map.of(), ""));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().data()).containsExactly(RESTAURANT);
    }

    @Test
    void listWithoutStatusAsksForEveryRestaurant() {
        when(reviewService.list(null)).thenReturn(List.of(RESTAURANT));

        ResponseEntity<ApiResponse<List<RestaurantDto>>> response = controller.list(
                new ApiRequest(new MockHttpServletRequest("GET", "/restaurant/admin/restaurants"), Map.of(), ""));

        assertThat(response.getBody().data()).containsExactly(RESTAURANT);
    }

    @Test
    void approvePassesTheAdminAndTheRestaurant() {
        when(reviewService.approve(ADMIN_ID, RESTAURANT_ID)).thenReturn(RESTAURANT);

        assertOk(controller.approve(decision("approve", "")));
    }

    @Test
    void rejectPassesTheTrimmedReason() {
        when(reviewService.reject(ADMIN_ID, RESTAURANT_ID, "Địa chỉ không rõ")).thenReturn(RESTAURANT);

        assertOk(controller.reject(decision("reject", "{\"note\":\"  Địa chỉ không rõ \"}")));
    }

    @Test
    void suspendPassesTheTrimmedReason() {
        when(reviewService.suspend(ADMIN_ID, RESTAURANT_ID, "Nhiều đơn bị huỷ")).thenReturn(RESTAURANT);

        assertOk(controller.suspend(decision("suspend", "{\"note\":\"Nhiều đơn bị huỷ \"}")));
    }

    @Test
    void reactivatePassesTheAdminAndTheRestaurant() {
        when(reviewService.reactivate(ADMIN_ID, RESTAURANT_ID)).thenReturn(RESTAURANT);

        assertOk(controller.reactivate(decision("reactivate", "")));
    }

    private static void assertOk(ResponseEntity<ApiResponse<RestaurantDto>> response) {
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().data()).isEqualTo(RESTAURANT);
    }

    private static ApiRequest decision(String action, String body) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("POST",
                "/restaurant/admin/restaurants/" + RESTAURANT_ID + "/" + action);
        servletRequest.addHeader("X-User-Id", String.valueOf(ADMIN_ID));
        return new ApiRequest(servletRequest, Map.of("id", String.valueOf(RESTAURANT_ID)), body);
    }
}
