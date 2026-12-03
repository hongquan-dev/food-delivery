package com.fooddelivery.apiflow.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link ApiFlowProperties}: binding of {@code api-flow.*} with an {@link ApplicationContextRunner}, and
 * {@link ApiFlowProperties#resolveExcludePaths()}.
 */
class ApiFlowPropertiesTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfig.class);

    @Configuration
    @EnableConfigurationProperties(ApiFlowProperties.class)
    static class PropertiesConfig {
    }

    private static ApiFlowProperties properties(boolean useDefaultExcludes, String... excludePaths) {
        ApiFlowProperties properties = new ApiFlowProperties();
        properties.setUseDefaultExcludes(useDefaultExcludes);
        properties.setExcludePaths(new ArrayList<>(List.of(excludePaths)));
        return properties;
    }

    @Test
    void everyPropertyHasADefault() {
        runner.run(context -> {
            ApiFlowProperties properties = context.getBean(ApiFlowProperties.class);
            assertThat(properties.getRoutesLocation()).isEqualTo("api-routes.xml");
            assertThat(properties.getMaxBodySize()).isEqualTo(DataSize.ofMegabytes(1));
            assertThat(properties.getExcludePaths()).isEmpty();
            assertThat(properties.isUseDefaultExcludes()).isTrue();
        });
    }

    @Test
    void bindsTheApiFlowProperties() {
        runner.withPropertyValues("api-flow.routes-location=routes/custom.xml", "api-flow.max-body-size=2KB",
                "api-flow.exclude-paths=/auth/.well-known/**,/auth/oauth2/callback/**",
                "api-flow.use-default-excludes=false").run(context -> {
                    ApiFlowProperties properties = context.getBean(ApiFlowProperties.class);
                    assertThat(properties.getRoutesLocation()).isEqualTo("routes/custom.xml");
                    assertThat(properties.getMaxBodySize().toBytes()).isEqualTo(2048);
                    assertThat(properties.getExcludePaths())
                            .containsExactly("/auth/.well-known/**", "/auth/oauth2/callback/**");
                    assertThat(properties.isUseDefaultExcludes()).isFalse();
                });
    }

    @Test
    void resolvedExcludesStartWithErrorThenTheDefaults() {
        assertThat(properties(true).resolveExcludePaths())
                .containsExactly("/error", "/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                        "/favicon.ico");
    }

    @Test
    void customExcludesAreAddedAfterTheDefaults() {
        assertThat(properties(true, "/auth/.well-known/**").resolveExcludePaths())
                .startsWith("/error", "/actuator/**")
                .endsWith("/auth/.well-known/**");
    }

    @Test
    void errorIsKeptWhenDefaultExcludesAreOff() {
        assertThat(properties(false, "/internal/**").resolveExcludePaths()).containsExactly("/error", "/internal/**");
    }

    @Test
    void customExcludesAreTrimmedDeduplicatedAndBlanksSkipped() {
        assertThat(properties(false, " /internal/** ", "/internal/**", "", "  ", "/error", "/actuator/**")
                .resolveExcludePaths())
                .containsExactly("/error", "/internal/**", "/actuator/**");
    }
}
