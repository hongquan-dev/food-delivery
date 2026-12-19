package com.fooddelivery.restaurant.repository;

import com.fooddelivery.restaurant.common.model.Restaurant;
import com.fooddelivery.restaurant.common.model.RestaurantStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Access to the {@code restaurants} table.
 *
 * <p>The {@code findForUpdate...} methods lock the row ({@code SELECT ... FOR UPDATE}) until the caller's transaction
 * ends, so two status changes of the same restaurant run one after the other: the second one sees the status the
 * first one wrote and is refused if it no longer applies. They must be called inside a transaction.
 */
@Repository
public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {
    // One restaurant per owner (RestaurantService.create)
    boolean existsByOwnerUserId(Long ownerUserId);

    // The owner's restaurant (RestaurantService.findMine); unique, so at most one
    Optional<Restaurant> findByOwnerUserId(Long ownerUserId);

    // The owner's restaurant, locked for a status change (RestaurantService.resubmit)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Restaurant> findForUpdateByOwnerUserId(Long ownerUserId);

    // A restaurant, locked for a status change (RestaurantReviewService)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Restaurant> findForUpdateById(Long id);

    // Review queue of the admin: restaurants waiting the longest first
    List<Restaurant> findByStatusOrderBySubmittedAtAsc(RestaurantStatus status);

    List<Restaurant> findAllByOrderBySubmittedAtAsc();
}
