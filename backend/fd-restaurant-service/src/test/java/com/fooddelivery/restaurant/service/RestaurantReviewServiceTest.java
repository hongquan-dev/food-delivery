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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingSupplier;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link RestaurantReviewService}, with mocked repositories ({@code save} returns the entity it gets) and
 * a fixed {@link Clock}. Each decision is checked on the status it applies to (new status, note, reviewer, history
 * row) and refused on every other status, without any change.
 */
class RestaurantReviewServiceTest {

    private static final long ADMIN_ID = 17939522301002L;
    private static final long RESTAURANT_ID = 17939522302001L;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T03:00:00Z"),
            ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final String NOTE = "Địa chỉ không rõ";

    private final RestaurantRepository restaurantRepository = mock(RestaurantRepository.class);
    private final RestaurantReviewRepository reviewRepository = mock(RestaurantReviewRepository.class);
    private final RestaurantReviewService service =
            new RestaurantReviewService(restaurantRepository, reviewRepository, CLOCK);

    /** One decision of the service with the status it applies to, the status it leads to and its note. */
    private record Decision(String name, ReviewAction action, RestaurantStatus from, RestaurantStatus to, String note,
                            Function<RestaurantReviewService, RestaurantDto> call) {
        @Override
        public String toString() { return name; }
    }

    private static final List<Decision> DECISIONS = List.of(
            new Decision("approve", ReviewAction.APPROVED, RestaurantStatus.PENDING, RestaurantStatus.ACTIVE, null,
                    s -> s.approve(ADMIN_ID, RESTAURANT_ID)),
            new Decision("reject", ReviewAction.REJECTED, RestaurantStatus.PENDING, RestaurantStatus.REJECTED, NOTE,
                    s -> s.reject(ADMIN_ID, RESTAURANT_ID, NOTE)),
            new Decision("suspend", ReviewAction.SUSPENDED, RestaurantStatus.ACTIVE, RestaurantStatus.SUSPENDED, NOTE,
                    s -> s.suspend(ADMIN_ID, RESTAURANT_ID, NOTE)),
            new Decision("reactivate", ReviewAction.REACTIVATED, RestaurantStatus.SUSPENDED, RestaurantStatus.ACTIVE,
                    null, s -> s.reactivate(ADMIN_ID, RESTAURANT_ID)));

    static Stream<Decision> decisions() {
        return DECISIONS.stream();
    }

    // Every decision paired with every status it does not apply to
    static Stream<Arguments> refusedDecisions() {
        return DECISIONS.stream().flatMap(decision -> Stream.of(RestaurantStatus.values())
                .filter(status -> status != decision.from())
                .map(status -> Arguments.of(decision, status)));
    }

    @BeforeEach
    void setUp() {
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void listWithAStatusReturnsOnlyThatStatusOldestSubmissionFirst() {
        Restaurant first = restaurant(RestaurantStatus.PENDING);
        Restaurant second = restaurant(RestaurantStatus.PENDING);
        when(restaurantRepository.findByStatusOrderBySubmittedAtAsc(RestaurantStatus.PENDING))
                .thenReturn(List.of(first, second));

        assertThat(service.list(RestaurantStatus.PENDING))
                .containsExactly(RestaurantDto.from(first), RestaurantDto.from(second));
    }

    @Test
    void listWithoutStatusReturnsEveryRestaurant() {
        Restaurant active = restaurant(RestaurantStatus.ACTIVE);
        when(restaurantRepository.findAllByOrderBySubmittedAtAsc()).thenReturn(List.of(active));

        assertThat(service.list(null)).containsExactly(RestaurantDto.from(active));
    }

    @ParameterizedTest
    @MethodSource("decisions")
    void decisionMovesTheRestaurantAndRecordsTheReviewer(Decision decision) {
        Restaurant restaurant = lockedRestaurant(decision.from());

        RestaurantDto result = decision.call().apply(service);

        assertThat(restaurant.getStatus()).isEqualTo(decision.to());
        assertThat(restaurant.getReviewNote()).isEqualTo(decision.note());
        assertThat(restaurant.getReviewedAt()).isEqualTo(LocalDateTime.now(CLOCK));
        assertThat(restaurant.getReviewedBy()).isEqualTo(ADMIN_ID);
        verify(restaurantRepository).save(restaurant);
        assertThat(result).isEqualTo(RestaurantDto.from(restaurant));
    }

    @ParameterizedTest
    @MethodSource("decisions")
    void decisionIsRecordedInTheHistory(Decision decision) {
        lockedRestaurant(decision.from());

        decision.call().apply(service);

        ArgumentCaptor<RestaurantReview> captor = ArgumentCaptor.forClass(RestaurantReview.class);
        verify(reviewRepository).save(captor.capture());
        RestaurantReview step = captor.getValue();
        assertThat(IdUtils.decodeObjectType(step.getId())).isEqualTo(EntityType.RESTAURANT_REVIEW);
        assertThat(step.getRestaurantId()).isEqualTo(RESTAURANT_ID);
        assertThat(step.getAction()).isEqualTo(decision.action());
        assertThat(step.getFromStatus()).isEqualTo(decision.from());
        assertThat(step.getToStatus()).isEqualTo(decision.to());
        assertThat(step.getNote()).isEqualTo(decision.note());
        assertThat(step.getActorUserId()).isEqualTo(ADMIN_ID);
    }

    @Test
    void reactivationClearsTheSuspensionReason() {
        Restaurant restaurant = lockedRestaurant(RestaurantStatus.SUSPENDED);
        restaurant.setReviewNote("Nhiều đơn bị huỷ");

        service.reactivate(ADMIN_ID, RESTAURANT_ID);

        assertThat(restaurant.getReviewNote()).isNull();
    }

    @ParameterizedTest
    @MethodSource("refusedDecisions")
    void decisionOnAnotherStatusGivesConflictAndChangesNothing(Decision decision, RestaurantStatus status) {
        Restaurant restaurant = lockedRestaurant(status);

        BusinessException e = error(() -> decision.call().apply(service));

        assertThat(e.getStatus()).isEqualTo(ApiStatus.CONFLICT);
        assertThat(e.getCode()).isEqualTo("INVALID_STATUS_TRANSITION");
        assertThat(restaurant.getStatus()).isEqualTo(status);
        assertThat(restaurant.getReviewedBy()).isNull();
        verify(restaurantRepository, never()).save(any());
        verify(reviewRepository, never()).save(any());
    }

    @ParameterizedTest
    @MethodSource("decisions")
    void decisionOnAnUnknownRestaurantGivesNotFound(Decision decision) {
        when(restaurantRepository.findForUpdateById(RESTAURANT_ID)).thenReturn(Optional.empty());

        BusinessException e = error(() -> decision.call().apply(service));

        assertThat(e.getStatus()).isEqualTo(ApiStatus.NOT_FOUND);
        assertThat(e.getCode()).isEqualTo("RESTAURANT_NOT_FOUND");
        verify(reviewRepository, never()).save(any());
    }

    private Restaurant lockedRestaurant(RestaurantStatus status) {
        Restaurant restaurant = restaurant(status);
        when(restaurantRepository.findForUpdateById(RESTAURANT_ID)).thenReturn(Optional.of(restaurant));
        return restaurant;
    }

    private static Restaurant restaurant(RestaurantStatus status) {
        Restaurant restaurant = new Restaurant(RESTAURANT_ID, 17939522301001L, "Phở Hà Nội", "12 Lý Thái Tổ",
                "+84912345678", null, status);
        restaurant.setSubmittedAt(LocalDateTime.parse("2026-12-18T08:00:00"));
        return restaurant;
    }

    private static BusinessException error(ThrowingSupplier<?> call) {
        BusinessException e = catchThrowableOfType(BusinessException.class, call::get);
        assertThat(e).as("BusinessException").isNotNull();
        return e;
    }
}
