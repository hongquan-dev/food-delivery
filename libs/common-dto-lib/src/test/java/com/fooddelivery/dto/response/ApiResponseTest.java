package com.fooddelivery.dto.response;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of the factories and {@link ApiResponse#withStatus} of {@link ApiResponse}, without Spring. The JSON
 * form is covered by {@link ApiResponseJsonTest}.
 */
class ApiResponseTest {

    @Test
    void successUsesTheDefaultCodeAndMessage() {
        Instant before = Instant.now();
        ApiResponse<Map<String, Integer>> response = ApiResponse.success(Map.of("id", 7));
        Instant after = Instant.now();

        assertThat(response.success()).isTrue();
        assertThat(response.status()).isNull();
        assertThat(response.code()).isEqualTo(ApiResponse.SUCCESS_CODE);
        assertThat(response.message()).isEqualTo(ApiResponse.SUCCESS_MESSAGE);
        assertThat(response.data()).isEqualTo(Map.of("id", 7));
        assertThat(response.errors()).isNull();
        assertThat(response.meta()).isNull();
        assertThat(response.timestamp()).isBetween(before, after);
        assertThat(response.path()).isNull();
    }

    @Test
    void successWithMessageKeepsTheCustomMessage() {
        ApiResponse<String> response = ApiResponse.success("order", "Order created");

        assertThat(response.code()).isEqualTo(ApiResponse.SUCCESS_CODE);
        assertThat(response.message()).isEqualTo("Order created");
        assertThat(response.data()).isEqualTo("order");
    }

    @Test
    void okIsASuccessWithoutData() {
        ApiResponse<Void> response = ApiResponse.ok();

        assertThat(response.success()).isTrue();
        assertThat(response.code()).isEqualTo(ApiResponse.SUCCESS_CODE);
        assertThat(response.data()).isNull();
    }

    @Test
    void pagePutsItemsInDataAndPaginationInMeta() {
        PageMeta meta = PageMeta.of(0, 2, 5);
        ApiResponse<List<String>> response = ApiResponse.page(List.of("a", "b"), meta);

        assertThat(response.success()).isTrue();
        assertThat(response.data()).containsExactly("a", "b");
        assertThat(response.meta()).isEqualTo(meta);
    }

    @Test
    void errorHasCodeMessagePathAndNoData() {
        ApiResponse<Object> response = ApiResponse.error("ORDER_NOT_FOUND", "Order not found", "/orders/7");

        assertThat(response.success()).isFalse();
        assertThat(response.status()).isNull();
        assertThat(response.code()).isEqualTo("ORDER_NOT_FOUND");
        assertThat(response.message()).isEqualTo("Order not found");
        assertThat(response.data()).isNull();
        assertThat(response.errors()).isNull();
        assertThat(response.path()).isEqualTo("/orders/7");
    }

    @Test
    void errorWithFieldErrorsKeepsThemInOrder() {
        List<FieldErrorDetail> errors = List.of(
                new FieldErrorDetail("price", "must be greater than 0"),
                new FieldErrorDetail("items[0].quantity", "required"));

        ApiResponse<Object> response = ApiResponse.error("BAD_REQUEST", "Invalid data", errors, "/foods");

        assertThat(response.errors()).containsExactlyElementsOf(errors);
    }

    @Test
    void withStatusReturnsACopyWithTheStatusAndLeavesTheOriginalUnchanged() {
        List<FieldErrorDetail> errors = List.of(new FieldErrorDetail("price", "required"));
        ApiResponse<Object> original = ApiResponse.error("BAD_REQUEST", "Invalid data", errors, "/foods");

        ApiResponse<Object> copy = original.withStatus(ApiStatus.BAD_REQUEST);

        assertThat(copy.status()).isEqualTo(400);
        assertThat(copy).usingRecursiveComparison().ignoringFields("status").isEqualTo(original);
        assertThat(original.status()).isNull();
    }

    // Regression: the caller's list used to be stored as is, so the body changed with it
    @Test
    void errorsCannotBeChangedThroughTheCallersList() {
        List<FieldErrorDetail> errors = new ArrayList<>(List.of(new FieldErrorDetail("price", "required")));
        ApiResponse<Object> response = ApiResponse.error("BAD_REQUEST", "Invalid data", errors, "/foods");

        errors.add(new FieldErrorDetail("name", "required"));

        assertThat(response.errors()).hasSize(1);
    }

    @Test
    void pageItemsCannotBeChangedThroughTheCallersList() {
        List<String> items = new ArrayList<>(List.of("a"));
        ApiResponse<List<String>> response = ApiResponse.page(items, PageMeta.of(0, 10, 1));

        items.add("b");

        assertThat(response.data()).containsExactly("a");
    }
}
