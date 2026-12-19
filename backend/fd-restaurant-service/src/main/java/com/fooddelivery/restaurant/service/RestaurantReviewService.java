package com.fooddelivery.restaurant.service;

import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.id.entity.EntityType;
import com.fooddelivery.id.entity.IdUtils;
import com.fooddelivery.restaurant.common.model.Restaurant;
import com.fooddelivery.restaurant.common.model.RestaurantReview;
import com.fooddelivery.restaurant.common.model.RestaurantStatus;
import com.fooddelivery.restaurant.common.model.ReviewAction;
import com.fooddelivery.restaurant.dto.RestaurantDto;
import com.fooddelivery.restaurant.repository.RestaurantRepository;
import com.fooddelivery.restaurant.repository.RestaurantReviewRepository;
import com.fooddelivery.web.exception.BusinessException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Business logic of the admin's APIs in {@code AdminRestaurantController}: the review queue and the four decisions
 * on a restaurant. The owner's side (create, resubmit) is {@link RestaurantService}.
 *
 * <p>A decision only applies to one status, the rest of the diagram is refused with 409
 * {@code INVALID_STATUS_TRANSITION}:
 * <pre>
 * approve     PENDING   -> ACTIVE
 * reject      PENDING   -> REJECTED   (reason required)
 * suspend     ACTIVE    -> SUSPENDED  (reason required)
 * reactivate  SUSPENDED -> ACTIVE
 * </pre>
 * Each decision locks the restaurant row, sets {@code reviewNote}, {@code reviewedAt} and {@code reviewedBy}, and
 * records one {@code restaurant_reviews} row, in one transaction. The reasons are checked by
 * {@code AdminRestaurantValidator} before reaching this class.
 */
@Service
public class RestaurantReviewService {
    private static final Logger log = LogManager.getLogger(RestaurantReviewService.class);

    private record Transition(RestaurantStatus from, RestaurantStatus to) {}

    private static final Map<ReviewAction, Transition> TRANSITIONS = Map.of(
            ReviewAction.APPROVED, new Transition(RestaurantStatus.PENDING, RestaurantStatus.ACTIVE),
            ReviewAction.REJECTED, new Transition(RestaurantStatus.PENDING, RestaurantStatus.REJECTED),
            ReviewAction.SUSPENDED, new Transition(RestaurantStatus.ACTIVE, RestaurantStatus.SUSPENDED),
            ReviewAction.REACTIVATED, new Transition(RestaurantStatus.SUSPENDED, RestaurantStatus.ACTIVE));

    private final RestaurantRepository restaurantRepository;
    private final RestaurantReviewRepository reviewRepository;
    private final Clock clock;

    public RestaurantReviewService(RestaurantRepository restaurantRepository,
                                   RestaurantReviewRepository reviewRepository, Clock clock) {
        this.restaurantRepository = restaurantRepository;
        this.reviewRepository = reviewRepository;
        this.clock = clock;
    }

    /**
     * Lists restaurants for the admin, the one sent for review the longest ago first.
     *
     * @param status only restaurants in this status; {@code null} for all of them
     * @return the restaurants, empty if none
     */
    public List<RestaurantDto> list(RestaurantStatus status) {
        List<Restaurant> restaurants = status == null
                ? restaurantRepository.findAllByOrderBySubmittedAtAsc()
                : restaurantRepository.findByStatusOrderBySubmittedAtAsc(status);
        return restaurants.stream().map(RestaurantDto::from).toList();
    }

    /**
     * Approves a pending restaurant: {@code PENDING} -> {@code ACTIVE}, review note cleared. Errors as in
     * {@link #reject}, without the reason.
     *
     * @param adminUserId user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param restaurantId ID from the path
     * @return the restaurant after the change
     */
    @Transactional
    public RestaurantDto approve(long adminUserId, long restaurantId) {
        return decide(adminUserId, restaurantId, ReviewAction.APPROVED, null);
    }

    /**
     * Refuses a pending restaurant with a reason shown to the owner: {@code PENDING} -> {@code REJECTED}. The owner
     * then corrects it and sends it again ({@link RestaurantService#resubmit}).
     *
     * <p>Throws {@code BusinessException} 404 {@code RESTAURANT_NOT_FOUND} if no restaurant has this ID, 409
     * {@code INVALID_STATUS_TRANSITION} if it is not {@code PENDING} (e.g. another admin decided first).
     *
     * @param adminUserId  user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param restaurantId ID from the path
     * @param note         trimmed, non-blank reason that passed {@code AdminRestaurantValidator}
     * @return the restaurant after the change
     */
    @Transactional
    public RestaurantDto reject(long adminUserId, long restaurantId, String note) {
        return decide(adminUserId, restaurantId, ReviewAction.REJECTED, note);
    }

    /**
     * Hides an active restaurant from customers with a reason shown to the owner: {@code ACTIVE} ->
     * {@code SUSPENDED}. Errors as in {@link #reject}, for a restaurant that is not {@code ACTIVE}.
     *
     * @param adminUserId  user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param restaurantId ID from the path
     * @param note         trimmed, non-blank reason that passed {@code AdminRestaurantValidator}
     * @return the restaurant after the change
     */
    @Transactional
    public RestaurantDto suspend(long adminUserId, long restaurantId, String note) {
        return decide(adminUserId, restaurantId, ReviewAction.SUSPENDED, note);
    }

    /**
     * Opens a suspended restaurant again: {@code SUSPENDED} -> {@code ACTIVE}, review note cleared. Errors as in
     * {@link #reject}, for a restaurant that is not {@code SUSPENDED}.
     *
     * @param adminUserId  user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param restaurantId ID from the path
     * @return the restaurant after the change
     */
    @Transactional
    public RestaurantDto reactivate(long adminUserId, long restaurantId) {
        return decide(adminUserId, restaurantId, ReviewAction.REACTIVATED, null);
    }

    // Applies one decision of TRANSITIONS; note is null for APPROVED and REACTIVATED, which clear the previous one.
    // Runs in the caller's transaction, which keeps the row locked until the history row is saved
    private RestaurantDto decide(long adminUserId, long restaurantId, ReviewAction action, String note) {
        Restaurant restaurant = restaurantRepository.findForUpdateById(restaurantId)
                .orElseThrow(() -> new BusinessException(ApiStatus.NOT_FOUND, "RESTAURANT_NOT_FOUND",
                        "Restaurant not found"));
        Transition transition = TRANSITIONS.get(action);
        RestaurantStatus from = restaurant.getStatus();
        if (from != transition.from()) {
            throw new BusinessException(ApiStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Cannot apply " + action + " to a " + from + " restaurant");
        }

        restaurant.setStatus(transition.to());
        restaurant.setReviewNote(note);
        restaurant.setReviewedAt(LocalDateTime.now(clock));
        restaurant.setReviewedBy(adminUserId);
        restaurant = restaurantRepository.save(restaurant);
        reviewRepository.save(new RestaurantReview(IdUtils.generate(EntityType.RESTAURANT_REVIEW),
                restaurant.getId(), action, from, transition.to(), note, adminUserId));

        log.info("Restaurant {} {} by admin {}: {} -> {}", restaurantId, action, adminUserId, from, transition.to());
        return RestaurantDto.from(restaurant);
    }
}
