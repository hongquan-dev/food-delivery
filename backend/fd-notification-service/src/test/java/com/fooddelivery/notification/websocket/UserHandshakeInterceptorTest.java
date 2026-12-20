package com.fooddelivery.notification.websocket;

import com.fooddelivery.dto.auth.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.socket.WebSocketHandler;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Unit tests of {@link UserHandshakeInterceptor} with mock servlet requests carrying the gateway's user headers: the
 * accepted caller is put in the session attributes, the others are refused with the right status and no attribute.
 */
class UserHandshakeInterceptorTest {

    private final UserHandshakeInterceptor interceptor =
            new UserHandshakeInterceptor(WebSocketTestSupport.properties(5));
    private final MockHttpServletResponse servletResponse = new MockHttpServletResponse();
    private final Map<String, Object> attributes = new HashMap<>();

    @Test
    void adminIsAcceptedWithUserAndRoleInTheSession() {
        boolean accepted = handshake("17939522301002", "ADMIN");

        assertThat(accepted).isTrue();
        assertThat(attributes).containsEntry(UserHandshakeInterceptor.USER_ID, 17939522301002L)
                .containsEntry(UserHandshakeInterceptor.ROLE, UserRole.ADMIN);
    }

    @Test
    void missingHeadersAreUnauthorized() {
        assertRefused(handshake(null, null), 401);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-1", ""})
    void malformedUserIdIsUnauthorized(String userId) {
        assertRefused(handshake(userId, "ADMIN"), 401);
    }

    @Test
    void unknownRoleIsUnauthorized() {
        assertRefused(handshake("17939522301002", "admin"), 401);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CUSTOMER", "RESTAURANT_OWNER", "DRIVER"})
    void roleNotAllowedIsForbidden(String role) {
        assertRefused(handshake("17939522301002", role), 403);
    }

    private boolean handshake(String userId, String role) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/notification/ws");
        if (userId != null) {
            servletRequest.addHeader("X-User-Id", userId);
        }
        if (role != null) {
            servletRequest.addHeader("X-User-Role", role);
        }
        return interceptor.beforeHandshake(new ServletServerHttpRequest(servletRequest),
                new ServletServerHttpResponse(servletResponse), mock(WebSocketHandler.class), attributes);
    }

    private void assertRefused(boolean accepted, int status) {
        assertThat(accepted).isFalse();
        assertThat(servletResponse.getStatus()).isEqualTo(status);
        assertThat(attributes).isEmpty();
    }
}
