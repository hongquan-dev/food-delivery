package com.fooddelivery.apiflow.route;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link RouteDefinition} built directly, as {@link ApiRegistry} does.
 */
class RouteDefinitionTest {

    private static RouteDefinition route(String path) {
        return new RouteDefinition("GET", path, PathPatternParser.defaultInstance.parse(path), null, null, null, null);
    }

    @Test
    void extractsVariablesNamedAsInTheXml() {
        assertThat(route("/orders/{id}/items/{itemId}").extractPathVariables("/orders/7/items/3"))
                .containsExactlyInAnyOrderEntriesOf(Map.of("id", "7", "itemId", "3"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"/items/caf%C3%A9|café", "/items/a%20b|a b", "/items/a%2Fb|a/b"})
    void variablesAreUrlDecoded(String requestPath, String expected) {
        assertThat(route("/items/{name}").extractPathVariables(requestPath)).containsEntry("name", expected);
    }

    @Test
    void nonMatchingPathGivesAnEmptyMap() {
        assertThat(route("/orders/{id}").extractPathVariables("/items/7")).isEmpty();
        assertThat(route("/orders/{id}").extractPathVariables("/orders/7/extra")).isEmpty();
    }

    @Test
    void exactPathGivesAnEmptyMap() {
        assertThat(route("/orders").extractPathVariables("/orders")).isEmpty();
    }

    @Test
    void regexVariableIsExtractedWhenItMatches() {
        RouteDefinition route = route("/orders/{id:\\d+}");

        assertThat(route.extractPathVariables("/orders/42")).containsEntry("id", "42");
        assertThat(route.extractPathVariables("/orders/abc")).isEmpty();
    }
}
