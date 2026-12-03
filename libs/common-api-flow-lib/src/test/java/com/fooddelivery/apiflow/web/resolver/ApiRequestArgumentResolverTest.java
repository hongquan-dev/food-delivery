package com.fooddelivery.apiflow.web.resolver;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.apiflow.route.ApiRegistry;
import com.fooddelivery.apiflow.web.filter.CachedBodyHttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.servlet.HandlerMapping;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link ApiRequestArgumentResolver} with the routes of {@code routes/registry/valid.xml} and the
 * parameters of {@link #handler}.
 */
class ApiRequestArgumentResolverTest {
    private final ApiRequestArgumentResolver resolver =
            new ApiRequestArgumentResolver(new ApiRegistry("routes/registry/valid.xml"));

    @SuppressWarnings("unused")
    void handler(ApiRequest request, String text, Object object) {
    }

    private static MethodParameter parameter(int index) throws NoSuchMethodException {
        Method method = ApiRequestArgumentResolverTest.class.getDeclaredMethod("handler", ApiRequest.class,
                String.class, Object.class);
        return new MethodParameter(method, index);
    }

    private ApiRequest resolve(MockHttpServletRequest request) throws NoSuchMethodException {
        return resolve(request, new ServletWebRequest(request));
    }

    private ApiRequest resolve(MockHttpServletRequest request, ServletWebRequest webRequest)
            throws NoSuchMethodException {
        return (ApiRequest) resolver.resolveArgument(parameter(0), null, webRequest, null);
    }

    @Test
    void supportsOnlyApiRequestParameters() throws NoSuchMethodException {
        assertThat(resolver.supportsParameter(parameter(0))).isTrue();
        assertThat(resolver.supportsParameter(parameter(1))).isFalse();
        assertThat(resolver.supportsParameter(parameter(2))).isFalse();
    }

    @Test
    void reusesTheInstanceStoredByTheInterceptor() throws NoSuchMethodException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/items/7");
        ApiRequest existing = new ApiRequest(request, Map.of(), "");
        request.setAttribute(ApiRequest.ATTRIBUTE, existing);

        assertThat(resolve(request)).isSameAs(existing);
    }

    @Test
    void createsAndStoresAnInstanceWhenThereIsNone() throws NoSuchMethodException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/items/7");

        ApiRequest created = resolve(request);

        assertThat(created).isNotNull();
        assertThat(request.getAttribute(ApiRequest.ATTRIBUTE)).isSameAs(created);
        assertThat(resolve(request)).isSameAs(created);
    }

    @Test
    void pathVariablesAreNamedAsInTheRoutesFile() throws NoSuchMethodException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/items/7/reviews/3");
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("springName", "ignored"));

        ApiRequest created = resolve(request);

        assertThat(created.getPathVariable("id").asInt()).isEqualTo(7);
        assertThat(created.getPathVariable("reviewId").asInt()).isEqualTo(3);
        assertThat(created.getPathVariable("springName").asString()).isNull();
    }

    // Excluded paths have no route, so the variables of the controller mapping are used
    @Test
    void pathVariablesOfAPathWithoutRouteComeFromTheControllerMapping() throws NoSuchMethodException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/ping/abc");
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("code", "abc"));

        assertThat(resolve(request).getPathVariable("code").asString()).isEqualTo("abc");
    }

    @Test
    void noRouteAndNoControllerVariablesGivesNoPathVariables() throws NoSuchMethodException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/ping");

        assertThat(resolve(request).getPathVariable("code").asString()).isNull();
    }

    @Test
    void bodyIsReadFromTheCachedRequest() throws NoSuchMethodException {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/items/7");
        CachedBodyHttpServletRequest cached = new CachedBodyHttpServletRequest(request,
                "{\"name\": \"Pho\"}".getBytes(StandardCharsets.UTF_8));

        ApiRequest created = resolve(request, new ServletWebRequest(cached));

        assertThat(created.getBody("name").asString()).isEqualTo("Pho");
        assertThat(created.getPathVariable("id").asInt()).isEqualTo(7);
    }

    @Test
    void createdInstanceReadsTheGivenUserHeaders() {
        ApiRequestArgumentResolver custom = new ApiRequestArgumentResolver(new ApiRegistry("routes/registry/valid.xml"),
                "X-Uid", "X-Role");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/items/7");
        request.addHeader("X-Uid", "17939522301001");

        ApiRequest created = (ApiRequest) custom.resolveArgument(null, null, new ServletWebRequest(request), null);

        assertThat(created.getUserId().asLong()).isEqualTo(17939522301001L);
    }

    @Test
    void uncachedRequestHasAnEmptyBody() throws NoSuchMethodException {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/items/7");
        request.setContent("{\"name\": \"Pho\"}".getBytes(StandardCharsets.UTF_8));

        assertThat(resolve(request).getBody("name")).isNull();
    }
}
