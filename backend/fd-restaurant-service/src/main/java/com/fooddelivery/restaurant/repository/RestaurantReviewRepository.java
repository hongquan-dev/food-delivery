package com.fooddelivery.restaurant.repository;

import com.fooddelivery.restaurant.common.model.RestaurantReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Access to the {@code restaurant_reviews} table. Only {@code save} is used: history rows are never updated or deleted.
 */
@Repository
public interface RestaurantReviewRepository extends JpaRepository<RestaurantReview, Long> {
}
