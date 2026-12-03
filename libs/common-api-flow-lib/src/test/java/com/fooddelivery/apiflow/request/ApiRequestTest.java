package com.fooddelivery.apiflow.request;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link ApiRequest} built over a {@link MockHttpServletRequest}, with path variables and a raw body given
 * directly as {@code ApiFlowInterceptor} and {@code ApiRequestArgumentResolver} do.
 */
class ApiRequestTest {

    record Item(String name, Integer quantity) {}

    record Price(BigDecimal amount) {}

    private static ApiRequest withBody(String body) {
        return new ApiRequest(new MockHttpServletRequest("POST", "/items"), Map.of(), body);
    }

    @Test
    void fullUrlIncludesTheQueryStringOnlyWhenPresent() {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/orders/7/items");
        servletRequest.setServerPort(8083);
        assertThat(new ApiRequest(servletRequest, Map.of(), "").getFullUrl())
                .isEqualTo("http://localhost:8083/orders/7/items");

        servletRequest.setQueryString("source=web&page=1");
        assertThat(new ApiRequest(servletRequest, Map.of(), "").getFullUrl())
                .isEqualTo("http://localhost:8083/orders/7/items?source=web&page=1");
    }

    @Test
    void getParamReturnsTheFirstValue() {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        servletRequest.addParameter("s", "a", "b");

        assertThat(new ApiRequest(servletRequest, Map.of(), "").getParam("s").asString()).isEqualTo("a");
    }

    @Test
    void getHeaderIgnoresTheNameCase() {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        servletRequest.addHeader("X-Client-Id", "mobile-1");

        assertThat(new ApiRequest(servletRequest, Map.of(), "").getHeader("x-client-id").asString())
                .isEqualTo("mobile-1");
    }

    @Test
    void getCookieMatchesTheExactNameAndTheFirstOneWins() {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        servletRequest.setCookies(new Cookie("refresh_token", "first"), new Cookie("refresh_token", "second"));
        ApiRequest request = new ApiRequest(servletRequest, Map.of(), "");

        assertThat(request.getCookie("refresh_token").asString()).isEqualTo("first");
        assertThat(request.getCookie("REFRESH_TOKEN").asString()).isNull();
    }

    @Test
    void getPathVariableReadsTheGivenVariables() {
        ApiRequest request = new ApiRequest(new MockHttpServletRequest(), Map.of("id", "7"), "");

        assertThat(request.getPathVariable("id").asInt()).isEqualTo(7);
    }

    // Absent values come back as a RequestValue, so a call such as getParam("page").asInt() never throws
    @Test
    void absentValuesAreNeverNull() {
        ApiRequest request = new ApiRequest(new MockHttpServletRequest(), Map.of(), "");

        assertThat(request.getParam("page").asString()).isNull();
        assertThat(request.getHeader("X-Client-Id").asString()).isNull();
        assertThat(request.getCookie("refresh_token").asString()).isNull();
        assertThat(request.getPathVariable("id").asString()).isNull();
        assertThat(request.getUserId().asString()).isNull();
        assertThat(request.getUserRole().asString()).isNull();
    }

    @Test
    void callerIsReadFromTheDefaultUserHeaders() {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        servletRequest.addHeader("X-User-Id", "17939522301001");
        servletRequest.addHeader("X-User-Role", "RESTAURANT_OWNER");
        ApiRequest request = new ApiRequest(servletRequest, Map.of(), "");

        assertThat(request.getUserId().asLong()).isEqualTo(17939522301001L);
        assertThat(request.getUserRole().asString()).isEqualTo("RESTAURANT_OWNER");
    }

    @Test
    void callerIsReadFromTheGivenUserHeaders() {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        servletRequest.addHeader("X-User-Id", "1");
        servletRequest.addHeader("X-Uid", "17939522301001");
        servletRequest.addHeader("X-Role", "ADMIN");
        ApiRequest request = new ApiRequest(servletRequest, Map.of(), "", "X-Uid", "X-Role");

        assertThat(request.getUserId().asLong()).isEqualTo(17939522301001L);
        assertThat(request.getUserRole().asString()).isEqualTo("ADMIN");
    }

    @Test
    void getBodyByNameReturnsATopLevelField() {
        ApiRequest request = withBody("{\"quantity\": 2, \"options\": {\"size\": \"L\"}}");

        assertThat(request.getBody("quantity").asInt()).isEqualTo(2);
        assertThat(request.getBody("options").get("size").asString()).isEqualTo("L");
        assertThat(request.getBody("missing")).isNull();
    }

    @Test
    void getBodyByNameReturnsAJsonNullAsANullNode() {
        JsonNode note = withBody("{\"note\": null}").getBody("note");

        assertThat(note).isNotNull();
        assertThat(note.isNull()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"[1, 2]", "\"text\"", "null"})
    void getBodyByNameReturnsNullWhenTheBodyIsNotAJsonObject(String body) {
        assertThat(withBody(body).getBody("text")).isNull();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "{not json"})
    void emptyOrInvalidBodyGivesNull(String body) {
        ApiRequest request = withBody(body);

        assertThat(request.getBody("name")).isNull();
        assertThat(request.getBody(Item.class)).isNull();
    }

    @Test
    void getBodyByClassIgnoresUnknownFieldsAndLeavesMissingOnesNull() {
        assertThat(withBody("{\"name\": \"Pho\", \"unknown\": true}").getBody(Item.class))
                .isEqualTo(new Item("Pho", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\": \"Pho\", \"quantity\": \"abc\"}", "[1, 2]", "null"})
    void getBodyByClassReturnsNullWhenTheBodyCannotBeConverted(String body) {
        assertThat(withBody(body).getBody(Item.class)).isNull();
    }

    // A double would round 0.1000000000000000000001 to 0.1
    @Test
    void decimalsAreKeptExactly() {
        ApiRequest request = withBody("{\"amount\": 0.1000000000000000000001}");
        BigDecimal exact = new BigDecimal("0.1000000000000000000001");

        assertThat(request.getBody("amount").decimalValue()).isEqualTo(exact);
        assertThat(request.getBody(Price.class).amount()).isEqualTo(exact);
    }
}
