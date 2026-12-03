package com.fooddelivery.apiflow.web.interceptor;

import com.fooddelivery.apiflow.route.ApiRegistry;
import com.fooddelivery.apiflow.web.filter.CachedBodyHttpServletRequest;
import com.fooddelivery.web.handler.ApiResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link ApiFlowInterceptor#preHandle} with the routes of {@code routes/registry/valid.xml} and
 * {@link MockHttpServletRequest}s: route lookup, role check from the user headers, JSON Schema. Validator calls need routes verified against a Spring context, so they are tested
 * end to end in {@code ApiFlowEndToEndTest}.
 */
class ApiFlowInterceptorTest {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String VALID_ITEM = "{\"name\": \"Pho\", \"quantity\": 2}";

    private final ApiFlowInterceptor interceptor = new ApiFlowInterceptor(new ApiRegistry("routes/registry/valid.xml"),
            new ApiResponseWriter(MAPPER));
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    private static HandlerMethod controllerMethod() throws NoSuchMethodException {
        return new HandlerMethod(new Object(), Object.class.getMethod("toString"));
    }

    // Wrapped as RequestCachingFilter does for a JSON body
    private static HttpServletRequest jsonRequest(String method, String path, String body) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setContentType("application/json");
        return new CachedBodyHttpServletRequest(request, body.getBytes(StandardCharsets.UTF_8));
    }

    private void assertRejected(boolean proceed, int status, String code) {
        assertThat(proceed).isFalse();
        assertThat(response.getStatus()).isEqualTo(status);
        JsonNode body = MAPPER.readTree(response.getContentAsByteArray());
        assertThat(body.get("status").asInt()).isEqualTo(status);
        assertThat(body.get("code").asString()).isEqualTo(code);
    }

    @Test
    void declaredRouteWithoutSchemaOrValidatorProceeds() throws Exception {
        boolean proceed = interceptor.preHandle(new MockHttpServletRequest("GET", "/items/7"), response,
                controllerMethod());

        assertThat(proceed).isTrue();
        assertThat(response.getContentLength()).isZero();
    }

    @Test
    void undeclaredMethodOrPathIsRejectedWith404() throws Exception {
        boolean proceed = interceptor.preHandle(new MockHttpServletRequest("DELETE", "/items"), response,
                controllerMethod());

        assertRejected(proceed, 404, "API_NOT_FOUND");
    }

    // Spring falls back to the static resource handler when no controller method matches
    @Test
    void declaredRouteWithoutControllerMethodIsRejectedWith404() throws Exception {
        boolean proceed = interceptor.preHandle(new MockHttpServletRequest("GET", "/items"), response,
                new ResourceHttpRequestHandler());

        assertRejected(proceed, 404, "API_NOT_FOUND");
    }

    @Test
    void bodyMatchingTheSchemaProceeds() throws Exception {
        boolean proceed = interceptor.preHandle(jsonRequest("POST", "/items", "{\"name\": \"Pho\", \"quantity\": 2}"),
                response, controllerMethod());

        assertThat(proceed).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"name\": \"Pho\"}", "{\"name\": \"Pho\", \"quantity\": \"2\"}",
            "{\"name\": \"Pho\", \"quantity\": 2, \"extra\": 1}"})
    void bodyNotMatchingTheSchemaIsRejectedWith400(String body) throws Exception {
        boolean proceed = interceptor.preHandle(jsonRequest("POST", "/items", body), response, controllerMethod());

        assertRejected(proceed, 400, "INVALID_REQUEST_BODY");
    }

    // PATCH /items/{id} is limited to RESTAURANT_OWNER and ADMIN
    private static HttpServletRequest callerRequest(String userId, String role, String body) {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/items/7");
        request.setContentType("application/json");
        if (userId != null) {
            request.addHeader("X-User-Id", userId);
        }
        if (role != null) {
            request.addHeader("X-User-Role", role);
        }
        return new CachedBodyHttpServletRequest(request, body.getBytes(StandardCharsets.UTF_8));
    }

    @ParameterizedTest
    @ValueSource(strings = {"RESTAURANT_OWNER", "ADMIN"})
    void callerWithAnAllowedRoleProceeds(String role) throws Exception {
        boolean proceed = interceptor.preHandle(callerRequest("17939522301001", role, VALID_ITEM), response,
                controllerMethod());

        assertThat(proceed).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CUSTOMER", "restaurant_owner", "UNKNOWN", ""})
    void callerWithAnotherRoleIsRejectedWith403(String role) throws Exception {
        boolean proceed = interceptor.preHandle(callerRequest("17939522301001", role, VALID_ITEM), response,
                controllerMethod());

        assertRejected(proceed, 403, "ACCESS_DENIED");
    }

    @Test
    void callerWithoutRoleIsRejectedWith403() throws Exception {
        boolean proceed = interceptor.preHandle(callerRequest("17939522301001", null, VALID_ITEM), response,
                controllerMethod());

        assertRejected(proceed, 403, "ACCESS_DENIED");
    }

    // Without a user ID the request did not go through the gateway's token check, whatever role it claims
    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void requestWithoutUserIdIsRejectedWith401(String userId) throws Exception {
        boolean proceed = interceptor.preHandle(callerRequest(userId, "ADMIN", VALID_ITEM), response,
                controllerMethod());

        assertRejected(proceed, 401, "UNAUTHENTICATED");
    }

    @Test
    void requestWithoutAnyUserHeaderIsRejectedWith401() throws Exception {
        boolean proceed = interceptor.preHandle(callerRequest(null, null, VALID_ITEM), response, controllerMethod());

        assertRejected(proceed, 401, "UNAUTHENTICATED");
    }

    @Test
    void roleIsCheckedBeforeTheBody() throws Exception {
        boolean proceed = interceptor.preHandle(callerRequest("17939522301001", "CUSTOMER", "{}"), response,
                controllerMethod());

        assertRejected(proceed, 403, "ACCESS_DENIED");
    }

    @Test
    void configuredHeaderNamesAreRead() throws Exception {
        ApiFlowInterceptor custom = new ApiFlowInterceptor(new ApiRegistry("routes/registry/valid.xml"),
                new ApiResponseWriter(MAPPER), "X-Uid", "X-Role");
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/items/7");
        request.setContentType("application/json");
        request.addHeader("X-Uid", "17939522301001");
        request.addHeader("X-Role", "ADMIN");

        boolean proceed = custom.preHandle(new CachedBodyHttpServletRequest(request,
                VALID_ITEM.getBytes(StandardCharsets.UTF_8)), response, controllerMethod());

        assertThat(proceed).isTrue();
    }

    // RequestCachingFilter only caches JSON bodies, so the schema sees an empty body
    @Test
    void uncachedBodyIsRejectedOnASchemaRoute() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/items");
        request.setContentType("text/plain");
        request.setContent("{\"name\": \"Pho\", \"quantity\": 2}".getBytes(StandardCharsets.UTF_8));

        assertRejected(interceptor.preHandle(request, response, controllerMethod()), 400, "INVALID_REQUEST_BODY");
    }
}
