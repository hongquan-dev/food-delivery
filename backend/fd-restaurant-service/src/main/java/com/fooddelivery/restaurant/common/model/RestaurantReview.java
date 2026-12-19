package com.fooddelivery.restaurant.common.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * One step of the review history of a {@link Restaurant}, stored in the {@code restaurant_reviews} table (created by
 * {@code V2__add_restaurant_review.sql}, checked by Hibernate with {@code ddl-auto=validate}).
 *
 * <p>Rows are only inserted, never updated or deleted, so past rejections and their reasons stay visible after the
 * restaurant moves on. The ID has no generated value: the caller assigns it with
 * {@code IdUtils.generate(EntityType.RESTAURANT_REVIEW)}. {@code createdAt} is set by the JPA callback.
 */
@Entity
@Table(name = "restaurant_reviews")
public class RestaurantReview {

    @Id
    @Column(name = "id", unique = true, nullable = false)
    private Long id;

    @Column(name = "restaurant_id", nullable = false)
    private Long restaurantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 32)
    private ReviewAction action;

    // Status before the step; null for the first submission, when the restaurant is created
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 32)
    private RestaurantStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 32)
    private RestaurantStatus toStatus;

    // Reason written by the admin for REJECTED and SUSPENDED, null for the other steps
    @Column(name = "note", length = 1000)
    private String note;

    // users.id in auth-service of who made the step: the owner for SUBMITTED, the admin otherwise
    @Column(name = "actor_user_id", nullable = false)
    private Long actorUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public RestaurantReview() {}

    public RestaurantReview(Long id, Long restaurantId, ReviewAction action, RestaurantStatus fromStatus,
                            RestaurantStatus toStatus, String note, Long actorUserId) {
        this.id = id;
        this.restaurantId = restaurantId;
        this.action = action;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.note = note;
        this.actorUserId = actorUserId;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }

    public Long getRestaurantId() { return restaurantId; }

    public ReviewAction getAction() { return action; }

    public RestaurantStatus getFromStatus() { return fromStatus; }

    public RestaurantStatus getToStatus() { return toStatus; }

    public String getNote() { return note; }

    public Long getActorUserId() { return actorUserId; }

    public LocalDateTime getCreatedAt() { return createdAt; }
}
