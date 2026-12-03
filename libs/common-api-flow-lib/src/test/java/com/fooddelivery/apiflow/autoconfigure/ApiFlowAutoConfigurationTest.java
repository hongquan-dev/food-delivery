package com.fooddelivery.apiflow.autoconfigure;

import com.fooddelivery.apiflow.exception.ApiFlowConfigException;
import com.fooddelivery.apiflow.route.ApiRegistry;
import com.fooddelivery.apiflow.route.ApiRouteVerifier;
import com.fooddelivery.apiflow.web.advice.ApiFlowExceptionHandler;
import com.fooddelivery.apiflow.web.filter.RequestCachingFilter;
import com.fooddelivery.apiflow.web.interceptor.ApiFlowInterceptor;
import com.fooddelivery.web.autoconfigure.CommonWebAutoConfiguration;
import com.fooddelivery.web.handler.ApiResponseWriter;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.CharacterEncodingFilter;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link ApiFlowAutoConfiguration} with context runners: beans registered in a servlet application, back-off
 * in favour of the service's own beans, nothing in other application types, and startup failures.
 */
class ApiFlowAutoConfigurationTest {
    private static final AutoConfigurations AUTO_CONFIGURATIONS =
            AutoConfigurations.of(CommonWebAutoConfiguration.class, ApiFlowAutoConfiguration.class);

    // Spring MVC application without controllers, so an empty routes file is consistent with it
    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AUTO_CONFIGURATIONS)
            .withUserConfiguration(MvcConfig.class)
            .withPropertyValues("api-flow.routes-location=routes/registry/empty.xml");

    @Configuration
    @EnableWebMvc
    static class MvcConfig {
    }

    @Configuration
    static class CustomBeansConfig {

        @Bean
        ApiRegistry customApiRegistry() {
            return new ApiRegistry("routes/registry/empty.xml");
        }

        @Bean
        ApiFlowInterceptor customApiFlowInterceptor(ApiRegistry apiRegistry, ApiResponseWriter apiResponseWriter) {
            return new ApiFlowInterceptor(apiRegistry, apiResponseWriter);
        }

        @Bean
        FilterRegistrationBean<Filter> requestCachingFilter() {
            return new FilterRegistrationBean<>(new CharacterEncodingFilter());
        }
    }

    @Test
    void registersTheApiFlowBeansInAServletApplication() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(ApiRegistry.class);
            assertThat(context).hasSingleBean(ApiRouteVerifier.class);
            assertThat(context).hasSingleBean(ApiFlowInterceptor.class);
            assertThat(context).hasSingleBean(ApiFlowExceptionHandler.class);
            assertThat(context).hasBean("apiFlowWebMvcConfigurer");
            assertThat(context.getBean("requestCachingFilter", FilterRegistrationBean.class).getFilter())
                    .isInstanceOf(RequestCachingFilter.class);
        });
    }

    @Test
    void routesFileComesFromTheProperties() {
        runner.withPropertyValues("api-flow.routes-location=routes/registry/empty.xml").run(context ->
                assertThat(context.getBean(ApiRegistry.class).getApiRoutesLocation())
                        .isEqualTo("routes/registry/empty.xml"));
    }

    @Test
    void backsOffWhenTheServiceDeclaresItsOwnBeans() {
        runner.withUserConfiguration(CustomBeansConfig.class).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(ApiRegistry.class).hasBean("customApiRegistry");
            assertThat(context).hasSingleBean(ApiFlowInterceptor.class).hasBean("customApiFlowInterceptor");
            assertThat(context.getBean("requestCachingFilter", FilterRegistrationBean.class).getFilter())
                    .isInstanceOf(CharacterEncodingFilter.class);
        });
    }

    @Test
    void doesNothingOutsideAWebApplication() {
        new ApplicationContextRunner().withConfiguration(AUTO_CONFIGURATIONS)
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(ApiRegistry.class));
    }

    @Test
    void doesNothingInAReactiveApplication() {
        new ReactiveWebApplicationContextRunner().withConfiguration(AUTO_CONFIGURATIONS)
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(ApiRegistry.class));
    }

    @Test
    void missingRoutesFileStopsTheStartup() {
        runner.withPropertyValues("api-flow.routes-location=routes/registry/missing.xml").run(context ->
                assertThat(context).hasFailed().getFailure()
                        .rootCause().hasMessageContaining("routes/registry/missing.xml"));
    }

    // valid.xml declares routes that no controller of MvcConfig handles, which ApiRouteVerifier reports at startup
    @Test
    void routesInconsistentWithTheControllersStopTheStartup() {
        runner.withPropertyValues("api-flow.routes-location=routes/registry/valid.xml").run(context ->
                assertThat(context).hasFailed().getFailure()
                        .isInstanceOf(ApiFlowConfigException.class)
                        .hasMessageContaining("[GET] /items: no controller method is mapped to this method and path"));
    }

    @Test
    void isListedAsAnAutoConfiguration() {
        assertThat(ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader()).getCandidates())
                .contains(ApiFlowAutoConfiguration.class.getName());
    }
}
