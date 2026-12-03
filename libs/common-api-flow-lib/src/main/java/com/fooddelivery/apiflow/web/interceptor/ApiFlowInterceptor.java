package com.fooddelivery.apiflow.web.interceptor;

import com.fooddelivery.apiflow.exception.ApiFlowErrorCode;
import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.apiflow.route.ApiRegistry;
import com.fooddelivery.apiflow.route.RouteDefinition;
import com.fooddelivery.apiflow.validation.ResolvedValidator;
import com.fooddelivery.apiflow.validation.JsonSchemaUtil;
import com.fooddelivery.apiflow.web.RequestPaths;
import com.fooddelivery.apiflow.web.filter.CachedBodyHttpServletRequest;
import com.fooddelivery.dto.auth.UserRole;
import com.fooddelivery.web.handler.ApiResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Core of the API flow, run before every controller call on non-excluded paths. Checks in order, stopping at the
 * first failure:
 * <ul>
 *   <li>route declared and handled by a controller (404 {@code API_NOT_FOUND});</li>
 *   <li>if the route has {@code <roles>}: a user ID header is present (401 {@code UNAUTHENTICATED}) and the role
 *       header names one of the roles (403 {@code ACCESS_DENIED});</li>
 *   <li>body matches the route's {@code <schema>} (400 {@code INVALID_REQUEST_BODY});</li>
 *   <li>route's {@code <validator>} does not throw and, if it returns {@code boolean}, returns {@code true} (400
 *       {@code REQUEST_VALIDATION_FAILED}).</li>
 * </ul>
 * Rejected requests never reach the controller.
 *
 * <p>The user headers are trusted as they are: the gateway sets them from the access token and drops any value a
 * client sends, and services only listen on internal addresses.
 */
public class ApiFlowInterceptor implements HandlerInterceptor {
    private static final Logger log = LogManager.getLogger(ApiFlowInterceptor.class);

    private final ApiRegistry apiRegistry;
    private final ApiResponseWriter apiResponseWriter;
    private final String userIdHeader;
    private final String userRoleHeader;

    // Reads the caller from the default headers X-User-Id and X-User-Role
    public ApiFlowInterceptor(ApiRegistry apiRegistry, ApiResponseWriter apiResponseWriter) {
        this(apiRegistry, apiResponseWriter, ApiRequest.DEFAULT_USER_ID_HEADER, ApiRequest.DEFAULT_USER_ROLE_HEADER);
    }

    public ApiFlowInterceptor(ApiRegistry apiRegistry, ApiResponseWriter apiResponseWriter, String userIdHeader,
                              String userRoleHeader) {
        this.apiRegistry = apiRegistry;
        this.apiResponseWriter = apiResponseWriter;
        this.userIdHeader = userIdHeader;
        this.userRoleHeader = userRoleHeader;
    }

    // Returns true to continue to the controller, false after writing an error response
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String path = RequestPaths.withinApplication(request);
        String method = request.getMethod();

        RouteDefinition route = apiRegistry.getRoute(method, path);

        if (route == null) {
            log.warn("API not declared in routes config: [{}] {}", method, path);
            reject(request, response, ApiFlowErrorCode.API_NOT_FOUND);
            return false;
        }

        // Not a controller method (e.g. the static resource handler that Spring falls back to)
        if (!(handler instanceof HandlerMethod)) {
            log.warn("No controller method mapped for declared API: [{}] {}", method, path);
            reject(request, response, ApiFlowErrorCode.API_NOT_FOUND);
            return false;
        }

        // Before the body checks, so a caller without the right role learns nothing about the expected body
        if (!route.getRoles().isEmpty()) {
            String userId = request.getHeader(userIdHeader);
            if (userId == null || userId.isBlank()) {
                log.warn("No caller on a route limited to {}: [{}] {}", route.getRoles(), method, path);
                reject(request, response, ApiFlowErrorCode.UNAUTHENTICATED);
                return false;
            }
            String role = request.getHeader(userRoleHeader);
            if (!route.getRoles().contains(UserRole.fromName(role))) {
                log.warn("Role {} of user {} not in {}: [{}] {}", role, userId, route.getRoles(), method, path);
                reject(request, response, ApiFlowErrorCode.ACCESS_DENIED);
                return false;
            }
        }

        ResolvedValidator validator = route.getResolvedValidator();
        boolean hasValidator = validator != null;

        // The body is only needed (and decoded) when a schema or a validator will look at it
        String requestBody = "";
        if (route.getSchema() != null || hasValidator) {
            requestBody = CachedBodyHttpServletRequest.readCachedBody(request);
        }

        if (route.getSchema() != null && !JsonSchemaUtil.validate(route.getSchema(), requestBody)) {
            log.warn("Request body does not match schema {}: [{}] {}", route.getSchemaPath(), method, path);
            reject(request, response, ApiFlowErrorCode.INVALID_REQUEST_BODY);
            return false;
        }

        if (hasValidator) {
            ApiRequest apiRequest = new ApiRequest(request, route.extractPathVariables(path), requestBody,
                    userIdHeader, userRoleHeader);
            // Stored so that a controller parameter of type ApiRequest receives this same instance
            request.setAttribute(ApiRequest.ATTRIBUTE, apiRequest);
            // Exceptions thrown by the validator propagate to Spring's exception handling
            if (!validator.validate(apiRequest)) {
                log.warn("Validator {} rejected the request: [{}] {}", route.getValidator(), method, path);
                reject(request, response, ApiFlowErrorCode.REQUEST_VALIDATION_FAILED);
                return false;
            }
        }

        return true;
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, ApiFlowErrorCode error) throws Exception {
        apiResponseWriter.writeError(request, response, error.getStatus(), error.getCode(), error.getMessage());
    }
}
