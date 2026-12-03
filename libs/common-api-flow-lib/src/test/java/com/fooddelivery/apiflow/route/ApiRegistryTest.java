package com.fooddelivery.apiflow.route;

import com.fooddelivery.apiflow.exception.ApiFlowConfigException;
import com.fooddelivery.dto.auth.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Tests of {@link ApiRegistry} with the routes files under {@code src/test/resources/routes/registry}.
 */
class ApiRegistryTest {
    private static final String VALID = "routes/registry/valid.xml";

    @Test
    void loadsEveryRouteInFileOrder() {
        ApiRegistry registry = new ApiRegistry(VALID);

        assertThat(registry.getRoutes())
                .extracting(route -> route.getMethod() + " " + route.getPath())
                .containsExactly("GET /items", "POST /items", "GET /items/new", "GET /items/{id}",
                        "GET /items/{id}/reviews/{reviewId}", "GET /files/**", "PUT /items/{id}",
                        "PATCH /items/{id}");
    }

    // GET /items has no optional tag at all, PUT /items/{id} has them empty or blank
    @ParameterizedTest
    @CsvSource({"GET, /items", "PUT, /items/7"})
    void absentOrBlankOptionalTagsMeanNone(String method, String path) {
        RouteDefinition route = new ApiRegistry(VALID).getRoute(method, path);

        assertThat(route.getSchemaPath()).isNull();
        assertThat(route.getSchema()).isNull();
        assertThat(route.getValidator()).isNull();
        assertThat(route.getControllerName()).isNull();
        assertThat(route.getRoles()).isEmpty();
    }

    @Test
    void rolesAreSplitOnCommasTrimmedAndDeduplicated() {
        RouteDefinition route = new ApiRegistry(VALID).getRoute("PATCH", "/items/7");

        assertThat(route.getRoles()).containsExactlyInAnyOrder(UserRole.RESTAURANT_OWNER, UserRole.ADMIN);
    }

    @Test
    void valuesAreTrimmedAndTheMethodUpperCased() {
        RouteDefinition route = new ApiRegistry(VALID).getRoute("POST", "/items");

        assertThat(route.getMethod()).isEqualTo("POST");
        assertThat(route.getPath()).isEqualTo("/items");
        assertThat(route.getSchemaPath()).isEqualTo("schemas/flow/item.json");
        assertThat(route.getValidator()).isEqualTo("com.example.ItemValidator.validateCreate");
        assertThat(route.getControllerName()).isEqualTo("ItemController");
    }

    @Test
    void schemaIsPreloaded() {
        RouteDefinition route = new ApiRegistry(VALID).getRoute("POST", "/items");

        assertThat(route.getSchema()).isNotNull();
        assertThat(route.getSchema().get("required").toString()).isEqualTo("[\"name\",\"quantity\"]");
    }

    @Test
    void getRouteFindsAnExactPathWithAnyMethodCase() {
        ApiRegistry registry = new ApiRegistry(VALID);

        assertThat(registry.getRoute("get", "/items").getMethod()).isEqualTo("GET");
        assertThat(registry.getRoute("Post", "/items").getMethod()).isEqualTo("POST");
    }

    @Test
    void getRouteMatchesPatterns() {
        ApiRegistry registry = new ApiRegistry(VALID);

        assertThat(registry.getRoute("GET", "/items/7").getPath()).isEqualTo("/items/{id}");
        assertThat(registry.getRoute("GET", "/items/7/reviews/3").getPath()).isEqualTo("/items/{id}/reviews/{reviewId}");
        assertThat(registry.getRoute("GET", "/files/a/b/c.png").getPath()).isEqualTo("/files/**");
    }

    @Test
    void exactPathWinsOverAPattern() {
        assertThat(new ApiRegistry(VALID).getRoute("GET", "/items/new").getPath()).isEqualTo("/items/new");
    }

    @Test
    void moreSpecificPatternWinsWhateverTheFileOrder() {
        ApiRegistry registry = new ApiRegistry("routes/registry/specificity.xml");

        assertThat(registry.getRoute("GET", "/files/7").getPath()).isEqualTo("/files/{id}");
        assertThat(registry.getRoute("GET", "/files/7/raw").getPath()).isEqualTo("/files/**");
    }

    @Test
    void getRouteReturnsNullForAnUndeclaredMethodOrPath() {
        ApiRegistry registry = new ApiRegistry(VALID);

        assertThat(registry.getRoute("DELETE", "/items")).isNull();
        assertThat(registry.getRoute("DELETE", "/items/7")).isNull();
        assertThat(registry.getRoute("GET", "/orders")).isNull();
        assertThat(registry.getRoute("GET", "/items/7/other")).isNull();
    }

    @Test
    void emptyRoutesFileGivesAnEmptyRegistry() {
        ApiRegistry registry = new ApiRegistry("routes/registry/empty.xml");

        assertThat(registry.getRoutes()).isEmpty();
        assertThat(registry.getRoute("GET", "/items")).isNull();
    }

    // A missing or unreadable file is not a list of route problems, so it is not an ApiFlowConfigException
    @ParameterizedTest
    @ValueSource(strings = {"routes/registry/missing.xml", "routes/registry/malformed.xml"})
    void unreadableFileFailsWithIllegalStateException(String location) {
        assertThatThrownBy(() -> new ApiRegistry(location))
                .isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("Unable to load API routes config: " + location);
    }

    @Test
    void everyBrokenRouteIsReportedAtOnce() {
        ApiFlowConfigException exception = catchThrowableOfType(ApiFlowConfigException.class,
                () -> new ApiRegistry("routes/registry/invalid.xml"));

        assertThat(exception.getRoutesLocation()).isEqualTo("routes/registry/invalid.xml");
        assertThat(exception.getErrors()).hasSize(12);
        assertThat(exception.getErrors())
                .contains("[GET] /r1: invalid <roles>: must list at least one role, or be removed to allow any caller")
                .contains("[GET] /r2: invalid <roles>: unknown role '', expected one of "
                        + "[CUSTOMER, RESTAURANT_OWNER, DRIVER, ADMIN]")
                .contains("[GET] /r3: invalid <roles>: unknown role 'RESTAURANT_OWNR', expected one of "
                        + "[CUSTOMER, RESTAURANT_OWNER, DRIVER, ADMIN]");
        assertThat(exception.getErrors()).anySatisfy(error -> assertThat(error)
                .startsWith("[FETCH] /a: invalid <method> 'FETCH', expected one of [GET, POST, PUT, PATCH, DELETE"));
        assertThat(exception.getErrors()).anySatisfy(error -> assertThat(error)
                .startsWith("[] /b: invalid <method> 'null'"));
        assertThat(exception.getErrors())
                .contains("[GET] : <path> must not be empty and must start with '/'")
                .contains("[GET] items: <path> must not be empty and must start with '/'")
                .contains("[GET] /items/{itemId}: duplicate route (same as /items/{id})")
                .contains("[POST] /items: duplicate route");
        assertThat(exception.getErrors()).anySatisfy(error -> assertThat(error)
                .startsWith("[GET] /c/{id: invalid <path> pattern: "));
        assertThat(exception.getErrors()).anySatisfy(error -> assertThat(error)
                .startsWith("[POST] /orders: cannot load <schema> 'schemas/flow/missing.json': "));
        assertThat(exception.getErrors()).anySatisfy(error -> assertThat(error)
                .startsWith("[PUT] /orders: cannot load <schema> 'schemas/unsupported.json': ")
                .contains("#/properties/username: unsupported keyword 'minLength'"));
    }
}
