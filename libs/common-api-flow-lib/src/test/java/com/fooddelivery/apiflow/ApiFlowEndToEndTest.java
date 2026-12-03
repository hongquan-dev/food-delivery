package com.fooddelivery.apiflow;

import com.fooddelivery.apiflow.autoconfigure.ApiFlowAutoConfiguration;
import com.fooddelivery.apiflow.testapp.flow.FlowTestConfig;
import com.fooddelivery.web.autoconfigure.CommonWebAutoConfiguration;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.function.ThrowingConsumer;
import org.springframework.web.context.ConfigurableWebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests of the API flow (RequestCachingFilter -> ApiFlowInterceptor -> validator -> controller) through
 * MockMvc, on the application of {@link FlowTestConfig} with {@code routes/flow/flow-routes.xml} and the real
 * auto-configurations of the library and common-web-lib.
 */
class ApiFlowEndToEndTest {
    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CommonWebAutoConfiguration.class, ApiFlowAutoConfiguration.class))
            .withUserConfiguration(FlowTestConfig.class)
            .withPropertyValues("api-flow.routes-location=routes/flow/flow-routes.xml",
                    "api-flow.exclude-paths=/internal/**");

    // Starts the application with the extra properties and runs the test on a MockMvc that includes the library's
    // filter, as the servlet container would
    private void withMockMvc(String[] properties, ThrowingConsumer<MockMvc> test) {
        runner.withPropertyValues(properties).run(context -> {
            assertThat(context).hasNotFailed();
            Filter filter = context.getBean("requestCachingFilter", FilterRegistrationBean.class).getFilter();
            MockMvc mockMvc = MockMvcBuilders
                    .webAppContextSetup(context.getSourceApplicationContext(ConfigurableWebApplicationContext.class))
                    .addFilters(filter)
                    .build();
            test.accept(mockMvc);
        });
    }

    private void withMockMvc(ThrowingConsumer<MockMvc> test) {
        withMockMvc(new String[0], test);
    }

    @Test
    void declaredRouteReachesTheController() {
        withMockMvc(mockMvc -> mockMvc.perform(get("/items").param("q", "pho").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.q").value("pho")));
    }

    @Test
    void undeclaredPathIsRejectedWithApiNotFound() {
        withMockMvc(mockMvc -> mockMvc.perform(get("/orders").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("API_NOT_FOUND")));
    }

    // Spring MVC rejects the method before the interceptor runs; ApiFlowExceptionHandler turns its 405 into a 404
    @Test
    void undeclaredMethodOnAControllerPathIsRejectedWithApiNotFound() {
        withMockMvc(mockMvc -> mockMvc.perform(patch("/items").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("API_NOT_FOUND")));
    }

    @Test
    void wrongMethodOnAnExcludedPathKeepsThe405() {
        withMockMvc(mockMvc -> mockMvc.perform(post("/internal/ping/abc").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED")));
    }

    @Test
    void bodyNotMatchingTheSchemaIsRejectedBeforeTheValidator() {
        withMockMvc(mockMvc -> mockMvc.perform(post("/items").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON).content("{\"name\": \"Pho\", \"quantity\": \"2\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST_BODY")));
    }

    @Test
    void validatorBusinessExceptionIsReturnedWithItsFieldErrors() {
        withMockMvc(mockMvc -> mockMvc.perform(post("/items").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON).content("{\"name\": \" \", \"quantity\": 0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ITEM"))
                .andExpect(jsonPath("$.errors[*].field").value(contains("name", "quantity"))));
    }

    // The body was read by the API flow first; @RequestBody still gets it from the cache
    @Test
    void controllerReceivesTheBodyAndTheApiRequestTheValidatorChecked() {
        withMockMvc(mockMvc -> mockMvc.perform(post("/items").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON).content("{\"name\": \"Pho\", \"quantity\": 2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Pho"))
                .andExpect(jsonPath("$.data.sameRequest").value(true)));
    }

    @Test
    void booleanValidatorReturningFalseIsRejected() {
        withMockMvc(mockMvc -> mockMvc.perform(get("/items/0").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_VALIDATION_FAILED")));
    }

    @Test
    void pathVariablesAreNamedAsInTheRoutesFile() {
        withMockMvc(mockMvc -> mockMvc.perform(get("/items/5").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.itemId").value("5"))
                .andExpect(jsonPath("$.data.id").isEmpty())
                .andExpect(jsonPath("$.data.sameRequest").value(true)));
    }

    @Test
    void routeWithoutValidatorGivesTheControllerANewApiRequest() {
        withMockMvc(mockMvc -> mockMvc.perform(put("/items/9").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON).content("{\"name\": \"Bun\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.itemId").value("9"))
                .andExpect(jsonPath("$.data.name").value("Bun"))
                .andExpect(jsonPath("$.data.sameRequest").value(false)));
    }

    @Test
    void unexpectedValidatorExceptionIsAnInternalError() {
        withMockMvc(mockMvc -> mockMvc.perform(delete("/items/1").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR")));
    }

    @Test
    void excludedPathSkipsTheFlowAndUsesTheControllerVariableNames() {
        withMockMvc(mockMvc -> mockMvc.perform(get("/internal/ping/abc").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("abc")));
    }

    // Excluded paths reach the static resource handler, which answers its own 404 instead of API_NOT_FOUND
    @ParameterizedTest
    @ValueSource(strings = {"/error", "/actuator/health", "/favicon.ico"})
    void defaultExcludedPathsSkipTheFlow(String path) {
        withMockMvc(mockMvc -> mockMvc.perform(get(path).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND")));
    }

    @Test
    void defaultExcludesCanBeTurnedOff() {
        withMockMvc(new String[] {"api-flow.use-default-excludes=false"},
                mockMvc -> mockMvc.perform(get("/actuator/health").accept(MediaType.APPLICATION_JSON))
                        .andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.code").value("API_NOT_FOUND")));
    }

    @Test
    void errorPathStaysExcludedWithoutDefaultExcludes() {
        withMockMvc(new String[] {"api-flow.use-default-excludes=false"},
                mockMvc -> mockMvc.perform(get("/error").accept(MediaType.APPLICATION_JSON))
                        .andExpect(jsonPath("$.code").value("NOT_FOUND")));
    }

    @Test
    void bodyOverTheConfiguredMaxSizeIsRejectedWith413() {
        withMockMvc(new String[] {"api-flow.max-body-size=32B"},
                mockMvc -> mockMvc.perform(post("/items").contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\": \"" + "x".repeat(40) + "\", \"quantity\": 2}"))
                        .andExpect(status().isPayloadTooLarge())
                        .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE")));
    }

    // Routes and controller mappings do not include server.servlet.context-path, so the route is looked up without it
    @Test
    void declaredRouteIsFoundUnderAContextPath() {
        withMockMvc(mockMvc -> mockMvc.perform(get("/api/items").contextPath("/api").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()));
    }

    @Test
    void callerWithTheRouteRoleReachesTheControllerWithItsUser() {
        withMockMvc(mockMvc -> mockMvc.perform(get("/items/mine").header("X-User-Id", "17939522301001")
                        .header("X-User-Role", "CUSTOMER").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value("17939522301001"))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER")));
    }

    @Test
    void callerWithAnotherRoleIsRejectedWithAccessDenied() {
        withMockMvc(mockMvc -> mockMvc.perform(get("/items/mine").header("X-User-Id", "17939522301001")
                        .header("X-User-Role", "DRIVER").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED")));
    }

    @Test
    void roleRouteWithoutCallerIsRejectedWithUnauthenticated() {
        withMockMvc(mockMvc -> mockMvc.perform(get("/items/mine").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED")));
    }

    // The interceptor and the controller's ApiRequest both read the headers named by the properties
    @Test
    void userHeadersCanBeRenamed() {
        withMockMvc(new String[] {"api-flow.user-id-header=X-Uid", "api-flow.user-role-header=X-Role"},
                mockMvc -> mockMvc.perform(get("/items/mine").header("X-Uid", "17939522301001")
                                .header("X-Role", "CUSTOMER").accept(MediaType.APPLICATION_JSON))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.data.userId").value("17939522301001")));
    }
}
