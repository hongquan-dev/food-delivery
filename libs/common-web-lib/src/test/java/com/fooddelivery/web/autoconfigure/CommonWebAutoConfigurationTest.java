package com.fooddelivery.web.autoconfigure;

import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.web.exception.GlobalExceptionHandler;
import com.fooddelivery.web.handler.ApiResponseWriter;
import com.fooddelivery.web.requestid.RequestIdFilter;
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
import org.springframework.core.Ordered;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link CommonWebAutoConfiguration} with Spring Boot's context runners: the beans it registers in a servlet
 * application, the ObjectMapper it uses, how it backs off, and that it stays inactive outside a servlet application.
 */
class CommonWebAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CommonWebAutoConfiguration.class));

    @Test
    void isListedInAutoConfigurationImports() {
        assertThat(ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader()).getCandidates())
                .contains(CommonWebAutoConfiguration.class.getName());
    }

    @Test
    void registersBothBeansInServletApplication() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(GlobalExceptionHandler.class);
            assertThat(context).hasSingleBean(ApiResponseWriter.class);
        });
    }

    @Test
    void registersTheRequestIdFilterFirstForEveryDispatch() {
        runner.run(context -> {
            FilterRegistrationBean<?> registration = context.getBean("requestIdFilter", FilterRegistrationBean.class);
            assertThat(registration.getFilter()).isInstanceOf(RequestIdFilter.class);
            assertThat(registration.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
        });
    }

    @Test
    void requestIdFilterBacksOffForABeanOfTheSameName() {
        runner.withUserConfiguration(CustomRequestIdFilterConfig.class).run(context ->
                assertThat(context.getBean("requestIdFilter")).isSameAs(CustomRequestIdFilterConfig.FILTER));
    }

    @Test
    void writerUsesApplicationObjectMapper() {
        runner.withUserConfiguration(IndentingMapperConfig.class).run(context -> {
            ApiResponseWriter writer = context.getBean(ApiResponseWriter.class);
            assertThat(ReflectionTestUtils.getField(writer, "objectMapper"))
                    .isSameAs(context.getBean(ObjectMapper.class));

            MockHttpServletResponse response = new MockHttpServletResponse();
            writer.write(response, ApiStatus.OK, ApiResponse.ok());
            assertThat(response.getContentAsString()).contains("\n");
        });
    }

    // Jackson 3 writes the timestamp as an ISO-8601 string, e.g. "2026-11-16T08:30:00Z"
    @Test
    void writerFallsBackToStandaloneMapperWithoutObjectMapperBean() {
        runner.run(context -> {
            assertThat(context).doesNotHaveBean(ObjectMapper.class);

            MockHttpServletResponse response = new MockHttpServletResponse();
            context.getBean(ApiResponseWriter.class).write(response, ApiStatus.CREATED, ApiResponse.success("x"));

            JsonNode json = JsonMapper.builder().build().readTree(response.getContentAsByteArray());
            assertThat(json.get("status").asInt()).isEqualTo(201);
            assertThat(json.get("data").asString()).isEqualTo("x");
            assertThat(json.get("timestamp").isString()).isTrue();
            assertThat(json.get("timestamp").asString()).matches("\\d{4}-\\d{2}-\\d{2}T.*Z");
        });
    }

    @Test
    void backsOffWhenApplicationDefinesItsOwnBeans() {
        runner.withUserConfiguration(CustomBeansConfig.class).run(context -> {
            assertThat(context).hasSingleBean(GlobalExceptionHandler.class);
            assertThat(context.getBean(GlobalExceptionHandler.class)).isInstanceOf(CustomExceptionHandler.class);
            assertThat(context).hasSingleBean(ApiResponseWriter.class);
            assertThat(context.getBean(ApiResponseWriter.class)).isSameAs(CustomBeansConfig.WRITER);
        });
    }

    @Test
    void notActiveInNonWebApplication() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(CommonWebAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).doesNotHaveBean(GlobalExceptionHandler.class);
                    assertThat(context).doesNotHaveBean(ApiResponseWriter.class);
                    assertThat(context).doesNotHaveBean("requestIdFilter");
                });
    }

    @Test
    void notActiveInReactiveApplication() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(CommonWebAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).doesNotHaveBean(GlobalExceptionHandler.class);
                    assertThat(context).doesNotHaveBean(ApiResponseWriter.class);
                    assertThat(context).doesNotHaveBean("requestIdFilter");
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class IndentingMapperConfig {
        @Bean
        JsonMapper jsonMapper() {
            return JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
        }
    }

    static class CustomExceptionHandler extends GlobalExceptionHandler {
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomRequestIdFilterConfig {
        static final FilterRegistrationBean<RequestIdFilter> FILTER =
                new FilterRegistrationBean<>(new RequestIdFilter());

        @Bean
        FilterRegistrationBean<RequestIdFilter> requestIdFilter() {
            return FILTER;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomBeansConfig {
        static final ApiResponseWriter WRITER = new ApiResponseWriter(JsonMapper.builder().build());

        @Bean
        CustomExceptionHandler customExceptionHandler() {
            return new CustomExceptionHandler();
        }

        @Bean
        ApiResponseWriter customApiResponseWriter() {
            return WRITER;
        }
    }
}
