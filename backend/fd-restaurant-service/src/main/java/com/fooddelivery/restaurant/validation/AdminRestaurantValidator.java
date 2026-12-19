package com.fooddelivery.restaurant.validation;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.dto.response.FieldErrorDetail;
import com.fooddelivery.restaurant.common.model.RestaurantStatus;
import com.fooddelivery.restaurant.dto.ReviewNoteRequest;
import com.fooddelivery.web.exception.BusinessException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * Validators of the APIs in {@code AdminRestaurantController}, called by the API flow at request time, after the role
 * check and the JSON Schema, before the controller.
 *
 * <p>Only checks the input itself (status filter, restaurant ID, reason) and never queries the database; whether the
 * restaurant exists and whether the decision applies to its status belong to {@code RestaurantReviewService}.
 */
@Component
public class AdminRestaurantValidator {
    private static final Logger log = LogManager.getLogger(AdminRestaurantValidator.class);

    private static final int MAX_NOTE_LENGTH = 1000;

    /**
     * Validator of {@code GET /restaurant/admin/restaurants}: the optional {@code status} query parameter must be the
     * exact name of a {@code RestaurantStatus}, e.g. {@code PENDING}; absent means all restaurants.
     *
     * <p>Throws {@code BusinessException} 400 {@code INVALID_RESTAURANT_STATUS} with a field error on {@code status}
     * otherwise (wrong case or empty included).
     *
     * @param request the request
     */
    public void validateList(ApiRequest request) {
        String status = request.getParam("status").asString();
        if (status != null && Arrays.stream(RestaurantStatus.values()).noneMatch(s -> s.name().equals(status))) {
            throw new BusinessException(ApiStatus.BAD_REQUEST, "INVALID_RESTAURANT_STATUS",
                    "Restaurant status is invalid", List.of(new FieldErrorDetail("status",
                    "Status must be one of " + Arrays.toString(RestaurantStatus.values()))));
        }
    }

    /**
     * Validator of {@code POST /restaurant/admin/restaurants/{id}/approve} and {@code .../reactivate}, which have no
     * body: the {@code {id}} path variable must be a positive number.
     *
     * <p>Throws {@code BusinessException} 400 {@code INVALID_RESTAURANT_ID} with a field error on {@code id}
     * otherwise.
     *
     * @param request the request
     */
    public void validateDecision(ApiRequest request) {
        checkId(request);
    }

    /**
     * Validator of {@code POST /restaurant/admin/restaurants/{id}/reject} and {@code .../suspend}: the ID as in
     * {@link #validateDecision}, then the reason shown to the owner.
     *
     * <p>{@code schemas/review-note.json} has already checked that the body has only {@code note}, a string or
     * {@code null}. Throws {@code BusinessException} 400 {@code INVALID_RESTAURANT_ID} for the ID, then 400
     * {@code INVALID_REVIEW_NOTE} with a field error on {@code note} if the trimmed reason is missing, blank or longer
     * than 1000 characters.
     *
     * @param request the request, with a JSON body
     */
    public void validateDecisionWithNote(ApiRequest request) {
        checkId(request);

        String note = request.getBody(ReviewNoteRequest.class).normalized().note();
        String error = null;
        if (note == null || note.isEmpty()) {
            error = "Reason is required";
        } else if (note.length() > MAX_NOTE_LENGTH) {
            error = "Reason must be at most " + MAX_NOTE_LENGTH + " characters";
        }
        if (error != null) {
            throw new BusinessException(ApiStatus.BAD_REQUEST, "INVALID_REVIEW_NOTE", "Review note is invalid",
                    List.of(new FieldErrorDetail("note", error)));
        }
    }

    // A path such as /restaurant/admin/restaurants/abc/approve still matches the route, so the ID is checked here
    private static void checkId(ApiRequest request) {
        Long id = request.getPathVariable("id").asLong();
        log.info("[VALIDATE] [{}] {} | adminId={}, restaurantId={}", request.getMethod(), request.getPath(),
                request.getUserId(), id);
        if (id == null || id <= 0) {
            throw new BusinessException(ApiStatus.BAD_REQUEST, "INVALID_RESTAURANT_ID", "Restaurant ID is invalid",
                    List.of(new FieldErrorDetail("id", "Restaurant ID must be a positive number")));
        }
    }
}
