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
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.hibernate.exception.ConstraintViolationException.ConstraintKind.CHECK;
import static org.hibernate.exception.ConstraintViolationException.ConstraintKind.UNIQUE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link RestaurantService}, with mocked repositories (the owner has no restaurant unless a test says
 * otherwise, {@code saveAndFlush} and {@code save} return the entity they get), a mocked {@link RestaurantEventWriter}
 * (what it writes is tested in {@code RestaurantEventWriterTest}) and a fixed {@link Clock}. A race
 * between two creations of the same owner is reproduced by making {@code saveAndFlush} throw what Spring Data throws
 * when PostgreSQL rejects the insert.
 */
class RestaurantServiceTest {

    private static final long OWNER_ID = 17939522301001L;
    private static final long RESTAURANT_ID = 17939522302001L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T03:00:00Z"), ZONE);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);
    private static final CreateRestaurantRequest REQUEST =
            new CreateRestaurantRequest(" Phở Hà Nội ", " 12 Lý Thái Tổ ", "0912.345.678", "  ");

    private final RestaurantRepository restaurantRepository = mock(RestaurantRepository.class);
    private final RestaurantReviewRepository reviewRepository = mock(RestaurantReviewRepository.class);
    private final RestaurantEventWriter eventWriter = mock(RestaurantEventWriter.class);
    private final RestaurantService restaurantService =
            new RestaurantService(restaurantRepository, reviewRepository, eventWriter, CLOCK);

    @BeforeEach
    void setUp() {
        when(restaurantRepository.saveAndFlush(any(Restaurant.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void savesTheNormalizedRestaurantOfTheCallerAsPending() {
        RestaurantDto result = restaurantService.create(OWNER_ID, REQUEST);

        Restaurant saved = savedRestaurant();
        assertThat(saved.getOwnerUserId()).isEqualTo(OWNER_ID);
        assertThat(saved.getName()).isEqualTo("Phở Hà Nội");
        assertThat(saved.getAddress()).isEqualTo("12 Lý Thái Tổ");
        assertThat(saved.getPhoneNumber()).isEqualTo("+84912345678");
        assertThat(saved.getDescription()).isNull();
        assertThat(saved.getStatus()).isEqualTo(RestaurantStatus.PENDING);
        assertThat(saved.getSubmittedAt()).isEqualTo(NOW);
        assertThat(result).isEqualTo(RestaurantDto.from(saved));
    }

    @Test
    void idIsARestaurantId() {
        restaurantService.create(OWNER_ID, REQUEST);

        assertThat(IdUtils.decodeObjectType(savedRestaurant().getId())).isEqualTo(EntityType.RESTAURANT);
    }

    @Test
    void creationIsRecordedAsTheFirstSubmission() {
        restaurantService.create(OWNER_ID, REQUEST);

        RestaurantReview step = savedReview();
        assertThat(IdUtils.decodeObjectType(step.getId())).isEqualTo(EntityType.RESTAURANT_REVIEW);
        assertThat(step.getRestaurantId()).isEqualTo(savedRestaurant().getId());
        assertThat(step.getAction()).isEqualTo(ReviewAction.SUBMITTED);
        assertThat(step.getFromStatus()).isNull();
        assertThat(step.getToStatus()).isEqualTo(RestaurantStatus.PENDING);
        assertThat(step.getNote()).isNull();
        assertThat(step.getActorUserId()).isEqualTo(OWNER_ID);
    }

    // The event describes the saved restaurant, with its ID and the stored values
    @Test
    void creationWritesASubmittedEventOfTheSavedRestaurant() {
        restaurantService.create(OWNER_ID, REQUEST);

        Restaurant saved = savedRestaurant();
        verify(eventWriter).restaurantCreated(saved);
    }

    @Test
    void ownerWithARestaurantGivesConflict() {
        when(restaurantRepository.existsByOwnerUserId(OWNER_ID)).thenReturn(true);

        assertConflict(createError());
        verify(restaurantRepository, never()).saveAndFlush(any());
        verify(reviewRepository, never()).save(any());
        verifyNoInteractions(eventWriter);
    }

    // Constraint names may come back in any case from the database
    @ParameterizedTest
    @ValueSource(strings = {"uk_restaurants_owner_user_id", "UK_RESTAURANTS_OWNER_USER_ID"})
    void ownerConstraintViolationOnSaveGivesConflict(String constraint) {
        // Another request of the same owner saved a restaurant between the check and this save
        when(restaurantRepository.saveAndFlush(any(Restaurant.class)))
                .thenThrow(integrityViolation(UNIQUE, constraint));

        assertConflict(createError());
        verify(reviewRepository, never()).save(any());
        verifyNoInteractions(eventWriter);
    }

    @Test
    void otherIntegrityViolationOnSaveIsThrownAsItIs() {
        for (DataIntegrityViolationException error : List.of(
                integrityViolation(UNIQUE, "pk_restaurants"),
                integrityViolation(UNIQUE, null),
                integrityViolation(CHECK, "ck_restaurants_status"),
                new DataIntegrityViolationException("value too long for type character varying(100)"))) {
            when(restaurantRepository.saveAndFlush(any(Restaurant.class))).thenThrow(error);

            assertThat(catchThrowable(() -> restaurantService.create(OWNER_ID, REQUEST))).isSameAs(error);
        }
        verifyNoInteractions(eventWriter);
    }

    @Test
    void findMineReturnsTheOwnersRestaurant() {
        Restaurant restaurant = restaurant(RestaurantStatus.PENDING);
        when(restaurantRepository.findByOwnerUserId(OWNER_ID)).thenReturn(Optional.of(restaurant));

        assertThat(restaurantService.findMine(OWNER_ID)).isEqualTo(RestaurantDto.from(restaurant));
    }

    @Test
    void findMineWithoutRestaurantGivesNotFound() {
        when(restaurantRepository.findByOwnerUserId(OWNER_ID)).thenReturn(Optional.empty());

        assertNotFound(catchThrowableOfType(BusinessException.class, () -> restaurantService.findMine(OWNER_ID)));
    }

    @Test
    void resubmitSavesTheCorrectedInfoAndSendsTheRestaurantBackToPending() {
        Restaurant rejected = rejectedRestaurant();
        when(restaurantRepository.findForUpdateByOwnerUserId(OWNER_ID)).thenReturn(Optional.of(rejected));

        RestaurantDto result = restaurantService.resubmit(OWNER_ID,
                new CreateRestaurantRequest(" Phở Hà Nội 2 ", " 34 Hàng Bông ", "0987.654.321", " Phở gà "));

        assertThat(rejected.getName()).isEqualTo("Phở Hà Nội 2");
        assertThat(rejected.getAddress()).isEqualTo("34 Hàng Bông");
        assertThat(rejected.getPhoneNumber()).isEqualTo("+84987654321");
        assertThat(rejected.getDescription()).isEqualTo("Phở gà");
        assertThat(rejected.getStatus()).isEqualTo(RestaurantStatus.PENDING);
        assertThat(rejected.getSubmittedAt()).isEqualTo(NOW);
        assertThat(rejected.getReviewNote()).isNull();
        verify(restaurantRepository).save(rejected);
        assertThat(result).isEqualTo(RestaurantDto.from(rejected));
    }

    // The last admin decision is not undone by the owner sending the restaurant again
    @Test
    void resubmitKeepsTheLastReview() {
        Restaurant rejected = rejectedRestaurant();
        when(restaurantRepository.findForUpdateByOwnerUserId(OWNER_ID)).thenReturn(Optional.of(rejected));

        restaurantService.resubmit(OWNER_ID, REQUEST);

        assertThat(rejected.getReviewedAt()).isEqualTo(LocalDateTime.parse("2026-12-18T09:00:00"));
        assertThat(rejected.getReviewedBy()).isEqualTo(17939522301002L);
    }

    @Test
    void resubmitIsRecordedAsASubmissionFromRejected() {
        when(restaurantRepository.findForUpdateByOwnerUserId(OWNER_ID)).thenReturn(Optional.of(rejectedRestaurant()));

        restaurantService.resubmit(OWNER_ID, REQUEST);

        RestaurantReview step = savedReview();
        assertThat(step.getRestaurantId()).isEqualTo(RESTAURANT_ID);
        assertThat(step.getAction()).isEqualTo(ReviewAction.SUBMITTED);
        assertThat(step.getFromStatus()).isEqualTo(RestaurantStatus.REJECTED);
        assertThat(step.getToStatus()).isEqualTo(RestaurantStatus.PENDING);
        assertThat(step.getNote()).isNull();
        assertThat(step.getActorUserId()).isEqualTo(OWNER_ID);
    }

    // The restaurant clears its rejection reason, but the event still tells the admins what it was
    @Test
    void resubmitWritesAnEventWithTheReasonOfThePreviousRejection() {
        Restaurant rejected = rejectedRestaurant();
        when(restaurantRepository.findForUpdateByOwnerUserId(OWNER_ID)).thenReturn(Optional.of(rejected));

        restaurantService.resubmit(OWNER_ID, REQUEST);

        verify(eventWriter).restaurantResubmitted(rejected, "Địa chỉ không rõ");
        assertThat(rejected.getReviewNote()).isNull();
    }

    @Test
    void resubmitWithoutRestaurantGivesNotFound() {
        when(restaurantRepository.findForUpdateByOwnerUserId(OWNER_ID)).thenReturn(Optional.empty());

        assertNotFound(catchThrowableOfType(BusinessException.class,
                () -> restaurantService.resubmit(OWNER_ID, REQUEST)));
        verifyNoInteractions(eventWriter);
    }

    @ParameterizedTest
    @EnumSource(value = RestaurantStatus.class, names = "REJECTED", mode = EnumSource.Mode.EXCLUDE)
    void resubmitOfARestaurantThatIsNotRejectedGivesConflictAndChangesNothing(RestaurantStatus status) {
        Restaurant restaurant = restaurant(status);
        when(restaurantRepository.findForUpdateByOwnerUserId(OWNER_ID)).thenReturn(Optional.of(restaurant));

        BusinessException e = catchThrowableOfType(BusinessException.class,
                () -> restaurantService.resubmit(OWNER_ID, REQUEST));

        assertThat(e.getStatus()).isEqualTo(ApiStatus.CONFLICT);
        assertThat(e.getCode()).isEqualTo("INVALID_STATUS_TRANSITION");
        assertThat(restaurant.getStatus()).isEqualTo(status);
        assertThat(restaurant.getName()).isEqualTo("Phở Hà Nội");
        verify(restaurantRepository, never()).save(any());
        verify(reviewRepository, never()).save(any());
        verifyNoInteractions(eventWriter);
    }

    private static Restaurant restaurant(RestaurantStatus status) {
        return new Restaurant(RESTAURANT_ID, OWNER_ID, "Phở Hà Nội", "12 Lý Thái Tổ", "+84912345678", null, status);
    }

    private static Restaurant rejectedRestaurant() {
        Restaurant restaurant = restaurant(RestaurantStatus.REJECTED);
        restaurant.setReviewNote("Địa chỉ không rõ");
        restaurant.setSubmittedAt(LocalDateTime.parse("2026-12-17T08:00:00"));
        restaurant.setReviewedAt(LocalDateTime.parse("2026-12-18T09:00:00"));
        restaurant.setReviewedBy(17939522301002L);
        return restaurant;
    }

    private static void assertConflict(BusinessException e) {
        assertThat(e.getStatus()).isEqualTo(ApiStatus.CONFLICT);
        assertThat(e.getCode()).isEqualTo("RESTAURANT_ALREADY_EXISTS");
    }

    private static void assertNotFound(BusinessException e) {
        assertThat(e).as("BusinessException").isNotNull();
        assertThat(e.getStatus()).isEqualTo(ApiStatus.NOT_FOUND);
        assertThat(e.getCode()).isEqualTo("RESTAURANT_NOT_FOUND");
    }

    // What Spring Data throws when the database rejects the insert, with Hibernate's violation as the cause
    private static DataIntegrityViolationException integrityViolation(ConstraintKind kind, String constraint) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("constraint violated", new SQLException("rejected"), kind,
                        constraint));
    }

    private Restaurant savedRestaurant() {
        ArgumentCaptor<Restaurant> captor = ArgumentCaptor.forClass(Restaurant.class);
        verify(restaurantRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private RestaurantReview savedReview() {
        ArgumentCaptor<RestaurantReview> captor = ArgumentCaptor.forClass(RestaurantReview.class);
        verify(reviewRepository).save(captor.capture());
        return captor.getValue();
    }

    private BusinessException createError() {
        BusinessException e = catchThrowableOfType(BusinessException.class,
                () -> restaurantService.create(OWNER_ID, REQUEST));
        assertThat(e).as("BusinessException from create").isNotNull();
        return e;
    }
}
