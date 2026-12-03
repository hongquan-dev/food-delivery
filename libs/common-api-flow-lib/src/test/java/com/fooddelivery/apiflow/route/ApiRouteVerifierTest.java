package com.fooddelivery.apiflow.route;

import com.fooddelivery.apiflow.exception.ApiFlowConfigException;
import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.apiflow.testapp.verifier.OrderValidator;
import com.fooddelivery.apiflow.testapp.verifier.VerifierTestConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Tests of {@link ApiRouteVerifier} against the real Spring MVC application of {@link VerifierTestConfig}, with the
 * routes files under {@code src/test/resources/routes/verifier}.
 */
class ApiRouteVerifierTest {
    private static final String PACKAGE = "com.fooddelivery.apiflow.testapp.verifier";

    private static AnnotationConfigWebApplicationContext context;

    @BeforeAll
    static void startApplication() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(VerifierTestConfig.class);
        context.refresh();
    }

    @AfterAll
    static void stopApplication() {
        context.close();
    }

    private static ApiRegistry verify(String routesLocation, List<String> excludePaths) {
        ApiRegistry registry = new ApiRegistry(routesLocation);
        new ApiRouteVerifier(registry, context, excludePaths).afterSingletonsInstantiated();
        return registry;
    }

    private static List<String> brokenErrors() {
        ApiFlowConfigException exception = catchThrowableOfType(ApiFlowConfigException.class,
                () -> verify("routes/verifier/broken.xml", List.of("/error", "/internal/**", "/checks/hidden")));
        assertThat(exception).isNotNull();
        return exception.getErrors();
    }

    @Test
    void consistentRoutesPass() {
        assertThatCode(() -> verify("routes/verifier/consistent.xml", List.of("/internal/**", "/checks/**")))
                .doesNotThrowAnyException();
    }

    @Test
    void validatorsAreResolvedOnTheirRoutes() throws NoSuchMethodException {
        ApiRegistry registry = verify("routes/verifier/consistent.xml", List.of("/internal/**", "/checks/**"));

        RouteDefinition create = registry.getRoute("POST", "/orders");
        assertThat(create.getResolvedValidator()).isNotNull();
        assertThat(create.getResolvedValidator().bean()).isSameAs(context.getBean(OrderValidator.class));
        assertThat(create.getResolvedValidator().method())
                .isEqualTo(OrderValidator.class.getMethod("validateCreate", ApiRequest.class));
        assertThat(registry.getRoute("GET", "/orders/7").getResolvedValidator()).isNotNull();
        assertThat(registry.getRoute("GET", "/other").getResolvedValidator()).isNotNull();
        assertThat(registry.getRoute("GET", "/orders").getResolvedValidator()).isNull();
    }

    @Test
    void everyProblemIsReportedAtOnce() {
        assertThat(brokenErrors()).hasSize(14);
    }

    @Test
    void reportsAControllerThatDoesNotHandleTheRoute() {
        assertThat(brokenErrors()).contains(
                "[GET] /orders: <controller> 'OtherController' does not handle this method and path; it is handled by ["
                        + PACKAGE + ".OrderController]",
                "[GET] /orders/{id}: <controller> 'IdleController' does not handle this method and path; it is handled"
                        + " by [" + PACKAGE + ".OrderController]");
    }

    @Test
    void reportsAControllerNameThatIsNotAController() {
        assertThat(brokenErrors()).contains("[POST] /orders: <controller> 'MissingController' is not a controller class"
                + " (no @Controller/@RestController bean with this simple or full class name); this route is handled by ["
                + PACKAGE + ".OrderController]");
    }

    @Test
    void reportsARouteWithoutControllerMethod() {
        assertThat(brokenErrors()).contains("[DELETE] /orders: no controller method is mapped to this method and path");
    }

    @Test
    void reportsValidatorsThatDoNotResolve() {
        assertThat(brokenErrors()).contains(
                "[GET] /checks/a: <validator> 'validate' must be <full class name>.<method name>",
                "[GET] /checks/b: validator class not found: " + PACKAGE + ".NoSuchValidator",
                "[GET] /checks/c: validator class " + PACKAGE + ".NotABeanValidator is not a Spring bean (missing"
                        + " @Component, or outside the scanned packages?)",
                "[GET] /checks/d: more than one bean of validator class " + PACKAGE + ".DuplicateValidator",
                "[GET] /checks/e: validator method not found: public void missing(ApiRequest request) in " + PACKAGE
                        + ".OrderValidator",
                "[GET] /checks/f: validator method " + PACKAGE + ".OrderValidator.wrongReturn must return void or"
                        + " boolean",
                "[GET] /checks/g: validator method not found: public void wrongParam(ApiRequest request) in " + PACKAGE
                        + ".OrderValidator",
                "[GET] /checks/h: <validator> '" + PACKAGE + ".OrderValidator.' must be <full class name>.<method"
                        + " name>");
    }

    @Test
    void reportsUndeclaredControllerEndpoints() {
        assertThat(brokenErrors()).contains(
                "[GET] /other: controller endpoint OtherController#other is not declared in routes/verifier/broken.xml",
                "[ANY] /any: controller endpoint AnyMethodController#any is not declared in routes/verifier/broken.xml");
    }

    @Test
    void excludedEndpointsAreNotReported() {
        assertThat(brokenErrors()).noneMatch(error -> error.contains("/internal/ping")
                || error.contains("/checks/hidden"));
    }

    @Test
    void reportsEndpointsUnderPathsThatAreNotExcluded() {
        assertThatThrownBy(() -> verify("routes/verifier/consistent.xml", List.of("/checks/**")))
                .isInstanceOf(ApiFlowConfigException.class)
                .extracting(e -> ((ApiFlowConfigException) e).getErrors())
                .isEqualTo(List.of("[GET] /internal/ping: controller endpoint InternalController#ping is not declared"
                        + " in routes/verifier/consistent.xml"));
    }

    // Method.invoke from ResolvedValidator (another package) is refused for a non-public class, so startup fails
    // instead of every request to the route failing with 500
    @Test
    void rejectsAValidatorWhoseClassIsNotPublic() {
        assertThatThrownBy(() -> verify("routes/verifier/hidden-validator.xml",
                List.of("/orders/**", "/other", "/any", "/internal/**", "/checks/**")))
                .isInstanceOf(ApiFlowConfigException.class);
    }
}
