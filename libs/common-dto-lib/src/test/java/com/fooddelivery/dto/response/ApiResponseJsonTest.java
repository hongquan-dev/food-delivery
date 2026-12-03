package com.fooddelivery.dto.response;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of the JSON written for {@link ApiResponse} by a plain Jackson 3 {@link JsonMapper}, i.e. the body format the
 * clients read, produced by the Jackson annotations of the record, without Spring.
 */
class ApiResponseJsonTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().findAndAddModules().build();

    @Test
    void successBodyHasTheDocumentedFieldsInOrder() {
        ApiResponse<String> response = new ApiResponse<>(true, 200, "SUCCESS", "Success", "x", null, null,
                Instant.parse("2024-10-16T03:40:00Z"), null);

        assertThat(MAPPER.writeValueAsString(response)).isEqualTo(
                "{\"success\":true,\"status\":200,\"code\":\"SUCCESS\",\"message\":\"Success\",\"data\":\"x\","
                        + "\"timestamp\":\"2024-10-16T03:40:00Z\"}");
    }

    @Test
    void errorBodyHasEveryFieldInTheDocumentedOrder() {
        List<FieldErrorDetail> errors = List.of(new FieldErrorDetail("price", "must be greater than 0"));
        ApiResponse<Object> response = ApiResponse.error("BAD_REQUEST", "Invalid data", errors, "/orders/7")
                .withStatus(ApiStatus.BAD_REQUEST);

        JsonNode json = toTree(response);

        assertThat(fieldNames(json))
                .containsExactly("success", "status", "code", "message", "data", "errors", "timestamp", "path");
        assertThat(json.get("data").isNull()).isTrue();
        assertThat(fieldNames(json.get("errors").get(0))).containsExactly("field", "message");
        assertThat(json.get("errors").get(0).get("field").asString()).isEqualTo("price");
        assertThat(json.get("path").asString()).isEqualTo("/orders/7");
    }

    @Test
    void pageBodyWritesMetaBetweenDataAndTimestamp() {
        ApiResponse<List<String>> response = ApiResponse.page(List.of("a", "b"), PageMeta.of(1, 2, 5))
                .withStatus(ApiStatus.OK);

        JsonNode json = toTree(response);

        assertThat(fieldNames(json))
                .containsExactly("success", "status", "code", "message", "data", "meta", "timestamp");
        assertThat(fieldNames(json.get("meta"))).containsExactly("page", "size", "totalElements", "totalPages");
        assertThat(json.get("meta").get("totalPages").asInt()).isEqualTo(3);
    }

    // "data" has no @JsonInclude, so ok() still writes it, as null
    @Test
    void okWritesDataAsNull() {
        JsonNode json = toTree(ApiResponse.ok().withStatus(ApiStatus.OK));

        assertThat(json.has("data")).isTrue();
        assertThat(json.get("data").isNull()).isTrue();
    }

    @Test
    void emptyErrorsNullMetaAndNullPathAreOmitted() {
        JsonNode empty = toTree(ApiResponse.error("BAD_REQUEST", "Invalid data", List.of(), null));
        JsonNode nulls = toTree(ApiResponse.error("BAD_REQUEST", "Invalid data", null, null));

        assertThat(empty.has("errors")).isFalse();
        assertThat(nulls.has("errors")).isFalse();
        assertThat(nulls.has("meta")).isFalse();
        assertThat(nulls.has("path")).isFalse();
    }

    // A 14-digit ID stays a JSON number, so JavaScript clients read it without rounding
    @Test
    void longIdInDataIsWrittenAsANumber() {
        JsonNode json = toTree(ApiResponse.success(Map.of("id", 17290500004007L)));

        assertThat(json.get("data").get("id").isNumber()).isTrue();
        assertThat(json.get("data").get("id").asLong()).isEqualTo(17290500004007L);
    }

    private static JsonNode toTree(ApiResponse<?> response) {
        return MAPPER.readTree(MAPPER.writeValueAsString(response));
    }

    private static List<String> fieldNames(JsonNode node) {
        return node.propertyNames().stream().toList();
    }
}
