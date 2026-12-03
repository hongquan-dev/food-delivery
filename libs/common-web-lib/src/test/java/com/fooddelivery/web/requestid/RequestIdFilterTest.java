package com.fooddelivery.web.requestid;

import com.fooddelivery.dto.requestid.RequestIds;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.logging.log4j.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link RequestIdFilter} with mock servlet objects: the ID in the {@code ThreadContext} while the rest
 * of the chain runs, the response header, the ID kept for a later dispatch, and the thread left as it was.
 */
class RequestIdFilterTest {

    private static final String REQUEST_ID = "3f2a9c1e-7b4d-4e0a-9f1c-2d6e8b5a7c30";

    private final RequestIdFilter filter = new RequestIdFilter();
    private final AtomicReference<String> idInChain = new AtomicReference<>();

    @AfterEach
    void clear() {
        ThreadContext.clearMap();
    }

    @Test
    void idOfTheGatewayIsUsedAndReturned() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request(REQUEST_ID), response, recordingChain());

        assertThat(idInChain).hasValue(REQUEST_ID);
        assertThat(response.getHeader(RequestIds.HEADER)).isEqualTo(REQUEST_ID);
    }

    @Test
    void requestWithoutIdGetsANewOne() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request(null), response, recordingChain());

        assertThat(RequestIds.isValid(idInChain.get())).isTrue();
        assertThat(response.getHeader(RequestIds.HEADER)).isEqualTo(idInChain.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"has space", "a=b"})
    void invalidIdIsReplaced(String invalid) throws Exception {
        filter.doFilter(request(invalid), new MockHttpServletResponse(), recordingChain());

        assertThat(idInChain.get()).isNotEqualTo(invalid);
        assertThat(RequestIds.isValid(idInChain.get())).isTrue();
    }

    @Test
    void errorDispatchOfTheSameRequestKeepsItsId() throws Exception {
        MockHttpServletRequest request = request(null);
        filter.doFilter(request, new MockHttpServletResponse(), recordingChain());
        String first = idInChain.get();

        request.setDispatcherType(DispatcherType.ERROR);
        filter.doFilter(request, new MockHttpServletResponse(), recordingChain());

        assertThat(idInChain).hasValue(first);
    }

    @Test
    void previousValueOfTheThreadIsRestored() throws Exception {
        ThreadContext.put(RequestIds.THREAD_CONTEXT_KEY, "outer");

        filter.doFilter(request(REQUEST_ID), new MockHttpServletResponse(), recordingChain());

        assertThat(idInChain).hasValue(REQUEST_ID);
        assertThat(ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY)).isEqualTo("outer");
    }

    @Test
    void threadIsClearedEvenWhenTheChainFails() {
        MockFilterChain failing = new MockFilterChain(new HttpServlet() {
            @Override
            protected void service(HttpServletRequest request, HttpServletResponse response) throws IOException {
                throw new IOException("client went away");
            }
        });

        assertThatThrownBy(() -> filter.doFilter(request(REQUEST_ID), new MockHttpServletResponse(), failing))
                .isInstanceOf(IOException.class);
        assertThat(ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY)).isNull();
    }

    // Chain whose servlet records the request ID of the ThreadContext while it runs
    private MockFilterChain recordingChain() {
        return new MockFilterChain(new HttpServlet() {
            @Override
            protected void service(HttpServletRequest request, HttpServletResponse response) {
                idInChain.set(ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY));
            }
        });
    }

    // GET request with this X-Request-Id header, none if null
    private static MockHttpServletRequest request(String requestId) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/order/health");
        if (requestId != null) {
            request.addHeader(RequestIds.HEADER, requestId);
        }
        return request;
    }
}
