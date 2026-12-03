package com.fooddelivery.apiflow.web.filter;

import com.fooddelivery.web.handler.ApiResponseWriter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link RequestCachingFilter} run on {@link MockHttpServletRequest}s, with a real {@link ApiResponseWriter}
 * to check the 413 body.
 */
class RequestCachingFilterTest {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final int MAX_BODY_SIZE = 16;

    private final RequestCachingFilter filter = new RequestCachingFilter(MAX_BODY_SIZE, new ApiResponseWriter(MAPPER));
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockFilterChain chain = new MockFilterChain();

    private static MockHttpServletRequest request(String contentType, String body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/items");
        request.setContentType(contentType);
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    // Body sent with chunked transfer encoding: the length is unknown until the body is read
    private static MockHttpServletRequest chunkedRequest(String body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/items") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        request.setContentType("application/json");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    private void doFilter(HttpServletRequest request) throws ServletException, IOException {
        filter.doFilter(request, response, chain);
    }

    private void assertPayloadTooLarge() {
        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(413);
        JsonNode body = MAPPER.readTree(response.getContentAsByteArray());
        assertThat(body.get("status").asInt()).isEqualTo(413);
        assertThat(body.get("code").asString()).isEqualTo("PAYLOAD_TOO_LARGE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "application/json;charset=UTF-8", "application/problem+json"})
    void jsonBodyIsCachedForTheRestOfTheChain(String contentType) throws Exception {
        doFilter(request(contentType, "{\"a\": 1}"));

        assertThat(chain.getRequest()).isInstanceOf(CachedBodyHttpServletRequest.class);
        HttpServletRequest forwarded = (HttpServletRequest) chain.getRequest();
        assertThat(CachedBodyHttpServletRequest.readCachedBody(forwarded)).isEqualTo("{\"a\": 1}");
        assertThat(forwarded.getInputStream().readAllBytes()).isEqualTo("{\"a\": 1}".getBytes(StandardCharsets.UTF_8));
        assertThat(forwarded.getInputStream().readAllBytes()).isEqualTo("{\"a\": 1}".getBytes(StandardCharsets.UTF_8));
    }

    @ParameterizedTest
    @ValueSource(strings = {"multipart/form-data; boundary=x", "application/x-www-form-urlencoded", "text/plain",
            "not a media type"})
    void otherContentTypesPassThroughUntouched(String contentType) throws Exception {
        MockHttpServletRequest request = request(contentType, "x".repeat(MAX_BODY_SIZE * 2));

        doFilter(request);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void requestWithoutContentTypePassesThroughUntouched() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/items");

        doFilter(request);

        assertThat(chain.getRequest()).isSameAs(request);
    }

    @Test
    void bodyOfExactlyTheLimitIsAccepted() throws Exception {
        String body = "{\"a\": \"" + "x".repeat(MAX_BODY_SIZE - 9) + "\"}";
        assertThat(body).hasSize(MAX_BODY_SIZE);

        doFilter(request("application/json", body));

        assertThat(CachedBodyHttpServletRequest.readCachedBody((HttpServletRequest) chain.getRequest()))
                .isEqualTo(body);
    }

    @Test
    void emptyJsonBodyIsCachedAsEmpty() throws Exception {
        doFilter(request("application/json", ""));

        assertThat(CachedBodyHttpServletRequest.readCachedBody((HttpServletRequest) chain.getRequest())).isEmpty();
    }

    @Test
    void declaredContentLengthOverTheLimitIsRejectedWith413() throws Exception {
        doFilter(request("application/json", "x".repeat(MAX_BODY_SIZE + 1)));

        assertPayloadTooLarge();
    }

    @Test
    void chunkedBodyOverTheLimitIsRejectedWith413() throws Exception {
        doFilter(chunkedRequest("x".repeat(MAX_BODY_SIZE + 1)));

        assertPayloadTooLarge();
    }

    @Test
    void chunkedBodyWithinTheLimitIsCached() throws Exception {
        doFilter(chunkedRequest("{\"a\": 1}"));

        assertThat(CachedBodyHttpServletRequest.readCachedBody((HttpServletRequest) chain.getRequest()))
                .isEqualTo("{\"a\": 1}");
    }

    @Test
    void bodyIsDecodedWithTheCharsetOfTheContentType() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/items");
        request.setContentType("application/json;charset=ISO-8859-1");
        request.setContent("{\"name\": \"café\"}".getBytes(StandardCharsets.ISO_8859_1));

        doFilter(request);

        assertThat(CachedBodyHttpServletRequest.readCachedBody((HttpServletRequest) chain.getRequest()))
                .isEqualTo("{\"name\": \"café\"}");
    }
}
