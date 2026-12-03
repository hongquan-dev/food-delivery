package com.fooddelivery.apiflow.web.advice;

import com.fooddelivery.apiflow.exception.ApiFlowErrorCode;
import com.fooddelivery.apiflow.web.RequestPaths;
import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.web.handler.ResponseHandler;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.PathContainer;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.List;

/**
 * Answers a known path called with an undeclared method, e.g. {@code PATCH /items} when only {@code GET} and
 * {@code POST} are declared, with 404 {@code API_NOT_FOUND}, like any other undeclared method + path.
 *
 * <p>Spring MVC rejects such a request with {@code HttpRequestMethodNotSupportedException} before
 * {@code ApiFlowInterceptor} runs, which would otherwise give a 405. Excluded paths (e.g. {@code /actuator/**}) are not
 * part of the API flow and keep the 405 with its {@code Allow} header.
 *
 * <p>Ordered just before {@code GlobalExceptionHandler} (lowest precedence), so a service's own
 * {@code @RestControllerAdvice} still wins.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE - 1)
public class ApiFlowExceptionHandler {
    private static final Logger log = LogManager.getLogger(ApiFlowExceptionHandler.class);

    // Same patterns as the ones the interceptor skips, from ApiFlowProperties.resolveExcludePaths
    private final List<PathPattern> excludePatterns;

    public ApiFlowExceptionHandler(List<String> excludePaths) {
        this.excludePatterns = excludePaths.stream().map(PathPatternParser.defaultInstance::parse).toList();
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpServletRequest request,
                                                                     HttpRequestMethodNotSupportedException e) {
        // Path within the application, as matched by the exclude patterns of the interceptor
        String path = RequestPaths.withinApplication(request);

        if (isExcluded(path)) {
            log.warn("Request rejected with 405: {}", e.getMessage());
            return ResponseHandler.generateErrorResponse(ApiStatus.METHOD_NOT_ALLOWED, e.getHeaders(), null, null,
                    null);
        }

        log.warn("API not declared in routes config: [{}] {}", request.getMethod(), path);
        ApiFlowErrorCode error = ApiFlowErrorCode.API_NOT_FOUND;
        return ResponseHandler.generateErrorResponse(error.getStatus(), error.getCode(), error.getMessage(), null);
    }

    private boolean isExcluded(String path) {
        PathContainer container = PathContainer.parsePath(path);
        return excludePatterns.stream().anyMatch(pattern -> pattern.matches(container));
    }
}
