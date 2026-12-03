package com.fooddelivery.apiflow.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of {@link RequestPaths}, with {@link MockHttpServletRequest}.
 */
class RequestPathsTest {

    @Test
    void withoutContextPathTheUriIsReturnedAsIs() {
        assertThat(RequestPaths.withinApplication(request("", "/items/5"))).isEqualTo("/items/5");
    }

    @Test
    void contextPathIsRemoved() {
        assertThat(RequestPaths.withinApplication(request("/api", "/api/items/5"))).isEqualTo("/items/5");
    }

    @Test
    void uriIsNotDecoded() {
        assertThat(RequestPaths.withinApplication(request("/api", "/api/items/a%20b"))).isEqualTo("/items/a%20b");
    }

    private static MockHttpServletRequest request(String contextPath, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setContextPath(contextPath);
        return request;
    }
}
