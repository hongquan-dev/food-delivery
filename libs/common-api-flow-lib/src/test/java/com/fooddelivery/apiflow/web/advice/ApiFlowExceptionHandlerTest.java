package com.fooddelivery.apiflow.web.advice;

import com.fooddelivery.dto.response.ApiResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of {@link ApiFlowExceptionHandler}, called directly with a {@link MockHttpServletRequest} bound as the
 * current request (for the {@code path} of the body). The wiring into Spring MVC is covered by
 * {@code ApiFlowEndToEndTest}.
 */
class ApiFlowExceptionHandlerTest {
    private final ApiFlowExceptionHandler handler = new ApiFlowExceptionHandler(List.of("/error", "/actuator/**"));

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void undeclaredMethodOnAFlowPathGivesApiNotFound() {
        ResponseEntity<ApiResponse<Void>> response = handle(request("PATCH", "", "/items"));

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(response.getBody().code()).isEqualTo("API_NOT_FOUND");
        assertThat(response.getHeaders().getAllow()).isEmpty();
    }

    @Test
    void wrongMethodOnAnExcludedPathKeeps405WithAllowHeader() {
        ResponseEntity<ApiResponse<Void>> response = handle(request("POST", "", "/actuator/health"));

        assertThat(response.getStatusCode().value()).isEqualTo(405);
        assertThat(response.getBody().code()).isEqualTo("METHOD_NOT_ALLOWED");
        assertThat(response.getHeaders().getFirst(HttpHeaders.ALLOW)).isEqualTo("GET");
    }

    // Exclude patterns are relative to the application, so the context path is removed before matching
    @Test
    void excludedPathIsMatchedWithoutTheContextPath() {
        ResponseEntity<ApiResponse<Void>> response = handle(request("POST", "/api", "/api/actuator/health"));

        assertThat(response.getStatusCode().value()).isEqualTo(405);
    }

    private ResponseEntity<ApiResponse<Void>> handle(MockHttpServletRequest request) {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        return handler.handleMethodNotSupported(request,
                new HttpRequestMethodNotSupportedException(request.getMethod(), List.of("GET")));
    }

    private static MockHttpServletRequest request(String method, String contextPath, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setContextPath(contextPath);
        return request;
    }
}
