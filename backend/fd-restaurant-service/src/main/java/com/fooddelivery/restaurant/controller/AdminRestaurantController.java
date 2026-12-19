package com.fooddelivery.restaurant.controller;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.restaurant.common.model.RestaurantStatus;
import com.fooddelivery.restaurant.dto.RestaurantDto;
import com.fooddelivery.restaurant.dto.ReviewNoteRequest;
import com.fooddelivery.restaurant.service.RestaurantReviewService;
import com.fooddelivery.web.handler.ResponseHandler;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Admin's APIs for reviewing restaurants, under {@code /restaurant/admin/restaurants}: the review queue, and approving,
 * rejecting, suspending and reactivating a restaurant. Every route has {@code <roles>ADMIN</roles>}.
 *
 * <p>Each method receives the same {@code ApiRequest} instance that the route's {@code AdminRestaurantValidator}
 * checked, so the path ID and the status filter are already valid here; the admin is the caller, from
 * {@code X-User-Id}. Whether a decision applies is left to {@link RestaurantReviewService}, which answers 404
 * {@code RESTAURANT_NOT_FOUND} or 409 {@code INVALID_STATUS_TRANSITION}. Each decision returns the restaurant after the
 * change with 200.
 */
@RestController
@RequestMapping("/restaurant/admin/restaurants")
public class AdminRestaurantController {

    private final RestaurantReviewService reviewService;

    public AdminRestaurantController(RestaurantReviewService reviewService) {
        this.reviewService = reviewService;
    }

    /**
     * {@code GET /restaurant/admin/restaurants?status=PENDING}: restaurants for the admin, the one waiting the longest
     * first, with 200; without {@code status}, all of them.
     *
     * <p>Flow: gateway {@code JwtAuth} -> {@code <roles>ADMIN</roles>} -> {@code AdminRestaurantValidator.validateList}
     * (status name) -> this method -> {@link RestaurantReviewService#list}.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<RestaurantDto>>> list(ApiRequest request) {
        String status = request.getParam("status").asString();
        List<RestaurantDto> restaurants = reviewService.list(status == null ? null : RestaurantStatus.valueOf(status));
        return ResponseHandler.generateResponse(ApiStatus.OK, ApiResponse.success(restaurants));
    }

    /**
     * {@code POST /restaurant/admin/restaurants/{id}/approve}: {@code PENDING} -> {@code ACTIVE}, no body.
     *
     * <p>Flow: gateway {@code JwtAuth} -> {@code <roles>ADMIN</roles>} ->
     * {@code AdminRestaurantValidator.validateDecision} (ID) -> this method -> {@link RestaurantReviewService#approve}.
     */
    @PostMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<RestaurantDto>> approve(ApiRequest request) {
        return ok(reviewService.approve(adminId(request), restaurantId(request)));
    }

    /**
     * {@code POST /restaurant/admin/restaurants/{id}/reject}: {@code PENDING} -> {@code REJECTED}, body
     * {@code {"note": "..."}} with the reason shown to the owner.
     *
     * <p>Flow: gateway {@code JwtAuth} -> {@code <roles>ADMIN</roles>} -> {@code schemas/review-note.json} ->
     * {@code AdminRestaurantValidator.validateDecisionWithNote} (ID, reason) -> this method ->
     * {@link RestaurantReviewService#reject}.
     */
    @PostMapping("/{id}/reject")
    public ResponseEntity<ApiResponse<RestaurantDto>> reject(ApiRequest request) {
        return ok(reviewService.reject(adminId(request), restaurantId(request), note(request)));
    }

    /**
     * {@code POST /restaurant/admin/restaurants/{id}/suspend}: {@code ACTIVE} -> {@code SUSPENDED}, body
     * {@code {"note": "..."}} with the reason shown to the owner.
     *
     * <p>Flow: as {@link #reject}, then {@link RestaurantReviewService#suspend}.
     */
    @PostMapping("/{id}/suspend")
    public ResponseEntity<ApiResponse<RestaurantDto>> suspend(ApiRequest request) {
        return ok(reviewService.suspend(adminId(request), restaurantId(request), note(request)));
    }

    /**
     * {@code POST /restaurant/admin/restaurants/{id}/reactivate}: {@code SUSPENDED} -> {@code ACTIVE}, no body.
     *
     * <p>Flow: as {@link #approve}, then {@link RestaurantReviewService#reactivate}.
     */
    @PostMapping("/{id}/reactivate")
    public ResponseEntity<ApiResponse<RestaurantDto>> reactivate(ApiRequest request) {
        return ok(reviewService.reactivate(adminId(request), restaurantId(request)));
    }

    // Never null: the role check rejected requests without a user, and the gateway writes a numeric ID
    private static long adminId(ApiRequest request) {
        return request.getUserId().asLong();
    }

    // Never null: the validator rejected a missing or non-numeric ID
    private static long restaurantId(ApiRequest request) {
        return request.getPathVariable("id").asLong();
    }

    // Trimmed reason, already checked by the validator
    private static String note(ApiRequest request) {
        return request.getBody(ReviewNoteRequest.class).normalized().note();
    }

    private static ResponseEntity<ApiResponse<RestaurantDto>> ok(RestaurantDto restaurant) {
        return ResponseHandler.generateResponse(ApiStatus.OK, ApiResponse.success(restaurant));
    }
}
