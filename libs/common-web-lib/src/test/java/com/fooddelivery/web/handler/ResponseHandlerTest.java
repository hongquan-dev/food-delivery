package com.fooddelivery.web.handler;

import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.dto.response.FieldErrorDetail;
import com.fooddelivery.dto.response.PageMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link ResponseHandler}: every {@code generateResponse}/{@code generateErrorResponse} overload, the
 * status checks, the default code/message and the {@code path} read from the current request through
 * {@link RequestContextHolder}.
 */
class ResponseHandlerTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().findAndAddModules().build();

    private static final List<FieldErrorDetail> ERRORS = List.of(new FieldErrorDetail("price", "must be > 0"));

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void generateResponseSetsStatusOnResponseAndBody() {
        ResponseEntity<ApiResponse<String>> response = ResponseHandler.generateResponse(ApiStatus.OK,
                ApiResponse.success("pho"));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().isEmpty()).isTrue();
        assertThat(response.getBody().success()).isTrue();
        assertThat(response.getBody().status()).isEqualTo(200);
        assertThat(response.getBody().code()).isEqualTo(ApiResponse.SUCCESS_CODE);
        assertThat(response.getBody().data()).isEqualTo("pho");
        assertThat(response.getBody().path()).isNull();
    }

    @Test
    void generateResponseKeepsHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.LOCATION, "/orders/7");

        ResponseEntity<ApiResponse<String>> response = ResponseHandler.generateResponse(ApiStatus.CREATED, headers,
                ApiResponse.success("created", "Order created"));

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        assertThat(response.getHeaders().getFirst(HttpHeaders.LOCATION)).isEqualTo("/orders/7");
        assertThat(response.getBody().status()).isEqualTo(201);
        assertThat(response.getBody().message()).isEqualTo("Order created");
    }

    @Test
    void generateResponseAcceptsOkAndPageBodies() {
        ResponseEntity<ApiResponse<Void>> ok = ResponseHandler.generateResponse(ApiStatus.ACCEPTED, ApiResponse.ok());
        assertThat(ok.getStatusCode().value()).isEqualTo(202);
        assertThat(ok.getBody().status()).isEqualTo(202);
        assertThat(ok.getBody().data()).isNull();

        PageMeta meta = PageMeta.of(0, 2, 3);
        ResponseEntity<ApiResponse<List<String>>> page = ResponseHandler.generateResponse(ApiStatus.OK,
                ApiResponse.page(List.of("a", "b"), meta));
        assertThat(page.getBody().data()).containsExactly("a", "b");
        assertThat(page.getBody().meta()).isEqualTo(meta);
        assertThat(page.getBody().status()).isEqualTo(200);
    }

    // The path only belongs to error bodies, even inside an HTTP request
    @Test
    void generateResponseDoesNotSetPath() {
        bindRequest("/orders/7");

        assertThat(ResponseHandler.generateResponse(ApiStatus.OK, ApiResponse.ok()).getBody().path()).isNull();
    }

    @Test
    void generateResponseRejectsNullOrErrorStatus() {
        assertThatThrownBy(() -> ResponseHandler.generateResponse(null, ApiResponse.ok()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ResponseHandler.generateResponse(ApiStatus.NOT_FOUND, ApiResponse.ok()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("404");
    }

    @Test
    void generateResponseRejectsNullOrErrorBody() {
        assertThatThrownBy(() -> ResponseHandler.generateResponse(ApiStatus.OK, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ResponseHandler.generateResponse(ApiStatus.OK, ApiResponse.error("X", "x", null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void generateErrorResponseWithStatusOnlyUsesDefaultsAndRequestPath() {
        bindRequest("/orders/7");

        ResponseEntity<ApiResponse<Void>> response = ResponseHandler.generateErrorResponse(ApiStatus.NOT_FOUND);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        ApiResponse<Void> body = response.getBody();
        assertThat(body.success()).isFalse();
        assertThat(body.status()).isEqualTo(404);
        assertThat(body.code()).isEqualTo("NOT_FOUND");
        assertThat(body.message()).isEqualTo("Not Found");
        assertThat(body.data()).isNull();
        assertThat(body.errors()).isNullOrEmpty();
        assertThat(body.path()).isEqualTo("/orders/7");
        assertThat(body.timestamp()).isNotNull();
    }

    @Test
    void generateErrorResponseWithMessageKeepsDefaultCode() {
        ApiResponse<Void> body = ResponseHandler.<Void>generateErrorResponse(ApiStatus.NOT_FOUND, "Order 99 not found")
                .getBody();

        assertThat(body.code()).isEqualTo("NOT_FOUND");
        assertThat(body.message()).isEqualTo("Order 99 not found");
    }

    @Test
    void generateErrorResponseWithErrorsUsesDefaultMessage() {
        ApiResponse<Void> body = ResponseHandler.<Void>generateErrorResponse(ApiStatus.BAD_REQUEST, ERRORS).getBody();

        assertThat(body.status()).isEqualTo(400);
        assertThat(body.code()).isEqualTo("BAD_REQUEST");
        assertThat(body.message()).isEqualTo("Bad Request");
        assertThat(body.errors()).containsExactlyElementsOf(ERRORS);
    }

    @Test
    void generateErrorResponseWithMessageAndErrors() {
        ApiResponse<Void> body = ResponseHandler.<Void>generateErrorResponse(ApiStatus.UNPROCESSABLE_ENTITY,
                "Invalid food", ERRORS).getBody();

        assertThat(body.status()).isEqualTo(422);
        assertThat(body.code()).isEqualTo("UNPROCESSABLE_ENTITY");
        assertThat(body.message()).isEqualTo("Invalid food");
        assertThat(body.errors()).containsExactlyElementsOf(ERRORS);
    }

    @Test
    void generateErrorResponseWithCustomCode() {
        ApiResponse<Void> body = ResponseHandler.<Void>generateErrorResponse(ApiStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                "Order 99 not found", null).getBody();

        assertThat(body.code()).isEqualTo("ORDER_NOT_FOUND");
        assertThat(body.message()).isEqualTo("Order 99 not found");
        assertThat(body.errors()).isNullOrEmpty();
    }

    @Test
    void blankCodeAndMessageFallBackToStatusDefaults() {
        ApiResponse<Void> body = ResponseHandler.<Void>generateErrorResponse(ApiStatus.CONFLICT, "  ", "\t", null)
                .getBody();
        assertThat(body.code()).isEqualTo("CONFLICT");
        assertThat(body.message()).isEqualTo("Conflict");

        ApiResponse<Void> nulls = ResponseHandler.<Void>generateErrorResponse(ApiStatus.INTERNAL_SERVER_ERROR, null,
                null, null).getBody();
        assertThat(nulls.code()).isEqualTo("INTERNAL_ERROR");
        assertThat(nulls.message()).isEqualTo("Internal Server Error");
    }

    @Test
    void generateErrorResponseKeepsHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.RETRY_AFTER, "30");

        ResponseEntity<ApiResponse<Void>> response = ResponseHandler.generateErrorResponse(
                ApiStatus.TOO_MANY_REQUESTS, headers, "RATE_LIMITED", "Slow down", null);

        assertThat(response.getStatusCode().value()).isEqualTo(429);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("30");
        assertThat(response.getBody().status()).isEqualTo(429);
        assertThat(response.getBody().code()).isEqualTo("RATE_LIMITED");
    }

    @Test
    void errorPathIsNullOutsideRequest() {
        assertThat(ResponseHandler.generateErrorResponse(ApiStatus.BAD_GATEWAY).getBody().path()).isNull();
    }

    @Test
    void generateErrorResponseRejectsNullOrSuccessStatus() {
        assertThatThrownBy(() -> ResponseHandler.generateErrorResponse(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ResponseHandler.generateErrorResponse(ApiStatus.OK, "Fine"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("200");
        assertThatThrownBy(() -> ResponseHandler.generateErrorResponse(ApiStatus.CREATED, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // Empty errors and a null path are omitted from the JSON
    @Test
    void errorJsonOmitsEmptyErrorsAndNullPath() {
        JsonNode json = MAPPER.valueToTree(ResponseHandler.generateErrorResponse(ApiStatus.BAD_REQUEST, List.of())
                .getBody());

        assertThat(json.get("success").asBoolean()).isFalse();
        assertThat(json.get("status").asInt()).isEqualTo(400);
        assertThat(json.has("errors")).isFalse();
        assertThat(json.has("path")).isFalse();
    }

    @Test
    void errorJsonHasErrorsAndPath() {
        bindRequest("/foods");

        JsonNode json = MAPPER.valueToTree(ResponseHandler.generateErrorResponse(ApiStatus.BAD_REQUEST, ERRORS)
                .getBody());

        assertThat(json.get("errors").get(0).get("field").asString()).isEqualTo("price");
        assertThat(json.get("errors").get(0).get("message").asString()).isEqualTo("must be > 0");
        assertThat(json.get("path").asString()).isEqualTo("/foods");
    }

    private static void bindRequest(String uri) {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest("GET", uri)));
    }
}
