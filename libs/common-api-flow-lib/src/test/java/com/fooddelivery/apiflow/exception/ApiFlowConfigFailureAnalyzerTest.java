package com.fooddelivery.apiflow.exception;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.core.io.UrlResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link ApiFlowConfigFailureAnalyzer} and of its registration in {@code META-INF/spring.factories}.
 */
class ApiFlowConfigFailureAnalyzerTest {
    private final ApiFlowConfigFailureAnalyzer analyzer = new ApiFlowConfigFailureAnalyzer();

    private static ApiFlowConfigException configException() {
        return new ApiFlowConfigException("api-routes.xml",
                List.of("[POST] /orders/{id}: duplicate route (same as /orders/{orderId})",
                        "[GET] /orders: validator class not found: com.example.OrderValidatr"));
    }

    @Test
    void descriptionCountsAndListsEveryError() {
        FailureAnalysis analysis = analyzer.analyze(configException());

        assertThat(analysis.getDescription()).isEqualTo("The API routes config 'api-routes.xml' has 2 error(s):\n\n"
                + "    - [POST] /orders/{id}: duplicate route (same as /orders/{orderId})\n"
                + "    - [GET] /orders: validator class not found: com.example.OrderValidatr");
    }

    @Test
    void actionPointsToTheRoutesFileAndTheReadme() {
        FailureAnalysis analysis = analyzer.analyze(configException());

        assertThat(analysis.getAction())
                .startsWith("Fix the routes above in 'api-routes.xml' (or the controllers/validators they point to).")
                .contains("README of common-api-flow-lib");
    }

    // At startup the exception arrives wrapped by Spring, e.g. in a BeanCreationException
    @Test
    void findsTheExceptionInsideAWrappingException() {
        ApiFlowConfigException cause = configException();

        FailureAnalysis analysis = analyzer.analyze(new BeanCreationException("apiRegistry", "failed", cause));

        assertThat(analysis).isNotNull();
        assertThat(analysis.getCause()).isSameAs(cause);
    }

    @Test
    void ignoresOtherFailures() {
        assertThat(analyzer.analyze(new IllegalStateException("other"))).isNull();
    }

    @Test
    void isRegisteredInSpringFactories() throws IOException {
        List<String> analyzers = new ArrayList<>();
        for (URL url : Collections.list(getClass().getClassLoader().getResources("META-INF/spring.factories"))) {
            Properties properties = PropertiesLoaderUtils.loadProperties(new UrlResource(url));
            String value = properties.getProperty("org.springframework.boot.diagnostics.FailureAnalyzer");
            if (value != null) {
                analyzers.addAll(List.of(value.split("\\s*,\\s*")));
            }
        }

        assertThat(analyzers).contains(ApiFlowConfigFailureAnalyzer.class.getName());
    }
}
