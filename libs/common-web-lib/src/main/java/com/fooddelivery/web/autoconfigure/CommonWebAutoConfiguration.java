package com.fooddelivery.web.autoconfigure;

import com.fooddelivery.web.exception.GlobalExceptionHandler;
import com.fooddelivery.web.handler.ApiResponseWriter;
import com.fooddelivery.web.requestid.RequestIdFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Registers {@link GlobalExceptionHandler}, {@link ApiResponseWriter} and {@link RequestIdFilter} in every Spring MVC
 * service that depends on this library, without component scanning. Listed in
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}.
 *
 * <p>A service can replace each bean by declaring its own bean of the same type (e.g. a subclass), or named
 * {@code requestIdFilter} for the filter. Runs after
 * {@code JacksonAutoConfiguration}, referenced by name because it lives in {@code spring-boot-jackson} since Spring
 * Boot 4, a module this library does not need at compile time.
 */
@AutoConfiguration(afterName = "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class CommonWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    // Used by servlet filters and interceptors to write error responses with the same JSON settings as controllers.
    // Falls back to a standalone mapper if the application has no ObjectMapper bean. Jackson 3 writes dates as
    // ISO-8601 by default, e.g. "2026-11-16T08:30:00Z"
    @Bean
    @ConditionalOnMissingBean
    public ApiResponseWriter apiResponseWriter(ObjectProvider<ObjectMapper> objectMapper) {
        return new ApiResponseWriter(objectMapper.getIfAvailable(() -> JsonMapper.builder()
                .findAndAddModules()
                .build()));
    }

    // First filter of the chain, before the filters of the services and of common-api-flow-lib, so every log line of a
    // request has its ID. A service can replace it by declaring its own bean named "requestIdFilter"
    @Bean
    @ConditionalOnMissingBean(name = "requestIdFilter")
    public FilterRegistrationBean<RequestIdFilter> requestIdFilter() {
        FilterRegistrationBean<RequestIdFilter> registration = new FilterRegistrationBean<>(new RequestIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR, DispatcherType.ASYNC);
        return registration;
    }
}
