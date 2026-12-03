package com.fooddelivery.apiflow.autoconfigure;

import com.fooddelivery.apiflow.route.ApiRegistry;
import com.fooddelivery.apiflow.route.ApiRouteVerifier;
import com.fooddelivery.apiflow.web.advice.ApiFlowExceptionHandler;
import com.fooddelivery.apiflow.web.filter.RequestCachingFilter;
import com.fooddelivery.apiflow.web.interceptor.ApiFlowInterceptor;
import com.fooddelivery.apiflow.web.resolver.ApiRequestArgumentResolver;
import com.fooddelivery.web.autoconfigure.CommonWebAutoConfiguration;
import com.fooddelivery.web.handler.ApiResponseWriter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Entry point of the library: wires every bean of the API flow. Registered in
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}, so services only add the
 * dependency. Servlet (Spring MVC) applications only.
 *
 * <p>Request pipeline: {@link RequestCachingFilter} (caches JSON body, size limit) -> {@link ApiFlowInterceptor}
 * (route lookup, role, JSON Schema, business validator; skipped on excluded paths) -> controller, which may take a
 * {@code ApiRequest} parameter via {@link ApiRequestArgumentResolver}. {@link ApiFlowExceptionHandler} turns
 * Spring's 405 for an undeclared method into 404 {@code API_NOT_FOUND}. At startup, {@link ApiRegistry}
 * loads the routes file and {@link ApiRouteVerifier} cross-checks it against the controllers.
 *
 * <p>Error responses of the filter and the interceptor are written by the {@link ApiResponseWriter} bean of
 * {@link CommonWebAutoConfiguration} (common-web-lib), hence the ordering after it. {@code JacksonAutoConfiguration}
 * is referenced by name because it lives in {@code spring-boot-jackson} since Spring Boot 4, a module this library
 * does not need at compile time.
 */
@AutoConfiguration(after = CommonWebAutoConfiguration.class,
        afterName = "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(ApiFlowProperties.class)
public class ApiFlowAutoConfiguration {
    private static final Logger log = LogManager.getLogger(ApiFlowAutoConfiguration.class);

    // Loads and validates api-routes.xml when the bean is created (fails fast on a broken file)
    @Bean
    @ConditionalOnMissingBean
    public ApiRegistry apiRegistry(ApiFlowProperties properties) {
        return new ApiRegistry(properties.getRoutesLocation());
    }

    // Runs very early in the filter chain so the body is cached before any other filter reads it.
    // A service can replace it by declaring its own bean named "requestCachingFilter"
    @Bean
    @ConditionalOnMissingBean(name = "requestCachingFilter")
    public FilterRegistrationBean<RequestCachingFilter> requestCachingFilter(ApiFlowProperties properties,
                                                                            ApiResponseWriter apiResponseWriter) {
        FilterRegistrationBean<RequestCachingFilter> registration = new FilterRegistrationBean<>(
                new RequestCachingFilter(properties.getMaxBodySize().toBytes(), apiResponseWriter));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }

    // Startup check: routes <-> controller mappings, and resolution of every <validator>
    @Bean
    public ApiRouteVerifier apiRouteVerifier(ApiRegistry apiRegistry, ApplicationContext applicationContext,
                                             ApiFlowProperties properties) {
        return new ApiRouteVerifier(apiRegistry, applicationContext, properties.resolveExcludePaths());
    }

    @Bean
    @ConditionalOnMissingBean
    public ApiFlowInterceptor apiFlowInterceptor(ApiRegistry apiRegistry, ApiResponseWriter apiResponseWriter,
                                                 ApiFlowProperties properties) {
        return new ApiFlowInterceptor(apiRegistry, apiResponseWriter, properties.getUserIdHeader(),
                properties.getUserRoleHeader());
    }

    // Undeclared method on a known path -> 404 API_NOT_FOUND instead of Spring's 405
    @Bean
    @ConditionalOnMissingBean
    public ApiFlowExceptionHandler apiFlowExceptionHandler(ApiFlowProperties properties) {
        return new ApiFlowExceptionHandler(properties.resolveExcludePaths());
    }

    // Registers the interceptor (on every path except the excluded ones) and the ApiRequest argument resolver
    @Bean
    public WebMvcConfigurer apiFlowWebMvcConfigurer(ApiFlowInterceptor apiFlowInterceptor, ApiFlowProperties properties,
                                                    ApiRegistry apiRegistry) {
        List<String> excludePaths = properties.resolveExcludePaths();
        log.info("API flow excluded paths: {}", excludePaths);

        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(apiFlowInterceptor).excludePathPatterns(excludePaths);
            }

            @Override
            public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
                resolvers.add(new ApiRequestArgumentResolver(apiRegistry, properties.getUserIdHeader(),
                        properties.getUserRoleHeader()));
            }
        };
    }
}
