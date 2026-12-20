package com.fooddelivery.restaurant.service;

import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.id.entity.EntityType;
import com.fooddelivery.id.entity.IdUtils;
import com.fooddelivery.restaurant.common.model.Restaurant;
import com.fooddelivery.restaurant.common.model.RestaurantReview;
import com.fooddelivery.restaurant.common.model.RestaurantStatus;
import com.fooddelivery.restaurant.common.model.ReviewAction;
import com.fooddelivery.restaurant.dto.CreateRestaurantRequest;
import com.fooddelivery.restaurant.dto.RestaurantDto;
import com.fooddelivery.restaurant.event.RestaurantEventWriter;
import com.fooddelivery.restaurant.repository.RestaurantRepository;
import com.fooddelivery.restaurant.repository.RestaurantReviewRepository;
import com.fooddelivery.web.exception.BusinessException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Business logic of the owner's APIs in {@code RestaurantController}: create the restaurant, read it, and send it for
 * review again after a rejection. The admin side of the review is {@link RestaurantReviewService}.
 *
 * <p>Input reaching this class has already passed the role check of the API flow and {@code RestaurantValidator}
 * (required fields, format), so it is not checked again here; rules that need the database, such as one restaurant
 * per owner or the current status, live here instead. Every change of status also writes one row of
 * {@code restaurant_reviews}, in the same transaction. Each submission for review (creation, resubmission) also writes
 * a {@code RestaurantSubmittedForReview} event to the outbox through {@link RestaurantEventWriter}, in that same
 * transaction, so the admins are notified exactly when the change is committed.
 */
@Service
public class RestaurantService {
    private static final Logger log = LogManager.getLogger(RestaurantService.class);

    // Unique constraint of restaurants.owner_user_id, as named in V1__create_restaurants.sql
    private static final String OWNER_CONSTRAINT = "uk_restaurants_owner_user_id";

    private final RestaurantRepository restaurantRepository;
    private final RestaurantReviewRepository reviewRepository;
    private final RestaurantEventWriter eventWriter;
    private final Clock clock;

    public RestaurantService(RestaurantRepository restaurantRepository, RestaurantReviewRepository reviewRepository,
                             RestaurantEventWriter eventWriter, Clock clock) {
        this.restaurantRepository = restaurantRepository;
        this.reviewRepository = reviewRepository;
        this.eventWriter = eventWriter;
        this.clock = clock;
    }

    /**
     * Creates the restaurant of an owner, in status {@code PENDING}: creating it is its first submission for review,
     * recorded as a {@code SUBMITTED} step of its history and as a {@code RestaurantSubmittedForReview} event with
     * {@code fromStatus} {@code null}.
     *
     * <p>Throws {@code BusinessException} 409 {@code RESTAURANT_ALREADY_EXISTS} if the owner already has a restaurant,
     * also when another request of the same owner saves one between the check and the save. Any other database error
     * is thrown as it is. Nothing is saved when an error is thrown.
     *
     * @param ownerUserId user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param request     body that passed {@code RestaurantValidator.validateCreate}, not normalized yet
     * @return the created restaurant
     */
    @Transactional
    public RestaurantDto create(long ownerUserId, CreateRestaurantRequest request) {
        if (restaurantRepository.existsByOwnerUserId(ownerUserId)) {
            throw alreadyExists();
        }

        CreateRestaurantRequest body = request.normalized();
        Restaurant restaurant = new Restaurant(IdUtils.generate(EntityType.RESTAURANT), ownerUserId, body.name(),
                body.address(), body.phoneNumber(), body.description(), RestaurantStatus.PENDING);
        restaurant.setSubmittedAt(LocalDateTime.now(clock));
        try {
            // Flushed now so a unique constraint violation is thrown here, inside the try, and not at commit
            restaurant = restaurantRepository.saveAndFlush(restaurant);
        } catch (DataIntegrityViolationException e) {
            // The check above already looked for a restaurant. This only happens when two requests of the same
            // owner both pass it before either is saved
            if (!isOwnerConstraint(e)) {
                throw e;
            }
            throw alreadyExists();
        }
        reviewRepository.save(new RestaurantReview(IdUtils.generate(EntityType.RESTAURANT_REVIEW),
                restaurant.getId(), ReviewAction.SUBMITTED, null, RestaurantStatus.PENDING, null, ownerUserId));
        eventWriter.restaurantCreated(restaurant);

        log.info("Created restaurant {} '{}' for owner {}", restaurant.getId(), restaurant.getName(), ownerUserId);
        return RestaurantDto.from(restaurant);
    }

    /**
     * Finds the restaurant of an owner.
     *
     * <p>Throws {@code BusinessException} 404 {@code RESTAURANT_NOT_FOUND} if the owner has not created one yet; the
     * owner's screen then offers to create it.
     *
     * @param ownerUserId user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @return the owner's restaurant
     */
    public RestaurantDto findMine(long ownerUserId) {
        return restaurantRepository.findByOwnerUserId(ownerUserId)
                .map(RestaurantDto::from)
                .orElseThrow(RestaurantService::notFound);
    }

    /**
     * Saves the corrected info of an owner's rejected restaurant and sends it for review again: {@code REJECTED} ->
     * {@code PENDING}, with {@code submittedAt} set to now, the rejection reason cleared from the restaurant (it stays
     * in the history) and a {@code SUBMITTED} step recorded. A {@code RestaurantSubmittedForReview} event with
     * {@code fromStatus} {@code REJECTED} carries the cleared reason, so the admins see why it was rejected before.
     *
     * <p>Throws {@code BusinessException}:
     * <ul>
     *   <li>404 {@code RESTAURANT_NOT_FOUND} if the owner has no restaurant</li>
     *   <li>409 {@code INVALID_STATUS_TRANSITION} if the restaurant is not {@code REJECTED}: a pending restaurant is
     *       already waiting for review, an active or suspended one was already approved</li>
     * </ul>
     * The row is locked while the status is checked and changed, so a concurrent admin decision cannot slip between.
     *
     * @param ownerUserId user ID of the caller, from the {@code X-User-Id} header set by the gateway
     * @param request     body that passed {@code RestaurantValidator.validateResubmit}, not normalized yet
     * @return the restaurant, now {@code PENDING}
     */
    @Transactional
    public RestaurantDto resubmit(long ownerUserId, CreateRestaurantRequest request) {
        Restaurant restaurant = restaurantRepository.findForUpdateByOwnerUserId(ownerUserId)
                .orElseThrow(RestaurantService::notFound);
        if (restaurant.getStatus() != RestaurantStatus.REJECTED) {
            throw new BusinessException(ApiStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Only a rejected restaurant can be sent for review again, this one is " + restaurant.getStatus());
        }

        // Read before it is cleared below: the event tells the admins what was wrong last time
        String previousReviewNote = restaurant.getReviewNote();
        CreateRestaurantRequest body = request.normalized();
        restaurant.setName(body.name());
        restaurant.setAddress(body.address());
        restaurant.setPhoneNumber(body.phoneNumber());
        restaurant.setDescription(body.description());
        restaurant.setStatus(RestaurantStatus.PENDING);
        restaurant.setReviewNote(null);
        restaurant.setSubmittedAt(LocalDateTime.now(clock));
        restaurant = restaurantRepository.save(restaurant);
        reviewRepository.save(new RestaurantReview(IdUtils.generate(EntityType.RESTAURANT_REVIEW),
                restaurant.getId(), ReviewAction.SUBMITTED, RestaurantStatus.REJECTED, RestaurantStatus.PENDING,
                null, ownerUserId));
        eventWriter.restaurantResubmitted(restaurant, previousReviewNote);

        log.info("Resubmitted restaurant {} '{}' of owner {}", restaurant.getId(), restaurant.getName(), ownerUserId);
        return RestaurantDto.from(restaurant);
    }

    private static BusinessException notFound() {
        return new BusinessException(ApiStatus.NOT_FOUND, "RESTAURANT_NOT_FOUND", "This account has no restaurant yet");
    }

    private static BusinessException alreadyExists() {
        return new BusinessException(ApiStatus.CONFLICT, "RESTAURANT_ALREADY_EXISTS",
                "This account already has a restaurant");
    }

    // Whether the database rejected the insert because of the unique owner_user_id, not another constraint
    private static boolean isOwnerConstraint(DataIntegrityViolationException e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE
                    && violation.getConstraintName() != null) {
                return OWNER_CONSTRAINT.equals(violation.getConstraintName().toLowerCase(Locale.ROOT));
            }
        }
        return false;
    }
}
