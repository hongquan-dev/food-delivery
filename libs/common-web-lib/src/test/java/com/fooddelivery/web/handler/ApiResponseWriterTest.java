package com.fooddelivery.web.handler;

import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.dto.response.FieldErrorDetail;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of {@link ApiResponseWriter} writing to a {@link MockHttpServletResponse}: status, content type, UTF-8
 * body and the committed-response guard.
 */
class ApiResponseWriterTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().findAndAddModules().build();

    private final ApiResponseWriter writer = new ApiResponseWriter(MAPPER);

    @Test
    void writeErrorWritesErrorBodyWithRequestPath() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/orders");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.writeError(request, response, ApiStatus.NOT_FOUND, "API_NOT_FOUND", "API not found");

        assertThat(response.getStatus()).isEqualTo(404);
        JsonNode json = json(response);
        assertThat(json.get("success").asBoolean()).isFalse();
        assertThat(json.get("status").asInt()).isEqualTo(404);
        assertThat(json.get("code").asString()).isEqualTo("API_NOT_FOUND");
        assertThat(json.get("message").asString()).isEqualTo("API not found");
        assertThat(json.get("path").asString()).isEqualTo("/orders");
        assertThat(json.get("data").isNull()).isTrue();
        assertThat(json.has("errors")).isFalse();
    }

    @Test
    void writeSetsJsonContentTypeAndUtf8() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.writeError(new MockHttpServletRequest("GET", "/món-ăn"), response, ApiStatus.BAD_REQUEST,
                "INVALID_NAME", "Tên món ăn không hợp lệ");

        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getCharacterEncoding()).isEqualTo("UTF-8");
        String body = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(body).contains("Tên món ăn không hợp lệ");
        assertThat(MAPPER.readTree(body).get("message").asString()).isEqualTo("Tên món ăn không hợp lệ");
    }

    // The body's status always follows the HTTP status, whatever the body carried before
    @Test
    void writeOverridesBodyStatusWithHttpStatus() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ApiResponse<Void> body = ApiResponse.<Void>error("TOO_LARGE", "Body too large", "/x").withStatus(ApiStatus.OK);

        writer.write(response, ApiStatus.PAYLOAD_TOO_LARGE, body);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(json(response).get("status").asInt()).isEqualTo(413);
    }

    @Test
    void writeSuccessBodyWithData() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(response, ApiStatus.CREATED, ApiResponse.success(List.of("phở", "bún")));

        assertThat(response.getStatus()).isEqualTo(201);
        JsonNode json = json(response);
        assertThat(json.get("success").asBoolean()).isTrue();
        assertThat(json.get("status").asInt()).isEqualTo(201);
        assertThat(json.get("code").asString()).isEqualTo("SUCCESS");
        assertThat(json.get("data").get(0).asString()).isEqualTo("phở");
        assertThat(json.has("path")).isFalse();
    }

    @Test
    void writeIncludesFieldErrors() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(response, ApiStatus.BAD_REQUEST, ApiResponse.error("BAD_REQUEST", "Invalid",
                List.of(new FieldErrorDetail("price", "must be > 0")), "/foods"));

        JsonNode error = json(response).get("errors").get(0);
        assertThat(error.get("field").asString()).isEqualTo("price");
        assertThat(error.get("message").asString()).isEqualTo("must be > 0");
    }

    // Jackson 3 writes java.time values as ISO-8601 strings by default
    @Test
    void timestampIsIsoString() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(response, ApiStatus.OK, ApiResponse.ok());

        JsonNode timestamp = json(response).get("timestamp");
        assertThat(timestamp.isString()).isTrue();
        assertThat(timestamp.asString()).matches("\\d{4}-\\d{2}-\\d{2}T.*Z");
    }

    @Test
    void committedResponseIsLeftUntouched() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(200);
        response.setCommitted(true);

        writer.writeError(new MockHttpServletRequest("GET", "/orders"), response, ApiStatus.FORBIDDEN, "FORBIDDEN",
                "No");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).isNull();
        assertThat(response.getContentAsByteArray()).isEmpty();
    }

    private static JsonNode json(MockHttpServletResponse response) {
        return MAPPER.readTree(response.getContentAsByteArray());
    }
}
