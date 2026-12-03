package com.fooddelivery.web.requestid;

import com.fooddelivery.dto.requestid.RequestIds;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.logging.log4j.ThreadContext;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * First filter of every Spring MVC service: puts the request ID into the Log4j2 {@code ThreadContext} while the
 * request is handled, so every log line of the service for it carries the ID (log pattern {@code %X{requestId}}),
 * and returns it in the {@code X-Request-Id} response header. Registered by {@code CommonWebAutoConfiguration} at
 * {@code Ordered.HIGHEST_PRECEDENCE}, so even a request rejected by a later filter has it.
 *
 * <p>The ID is the {@code X-Request-Id} header set by the gateway; a request without a valid one (e.g. sent to the
 * service directly) gets a new ID. It is kept in a request attribute, so an error or async dispatch of the same
 * request uses the same ID. The previous value of the thread is put back after the request, never left on a pooled
 * thread.
 */
public class RequestIdFilter extends OncePerRequestFilter {

    // Request attribute holding the ID of the request, read by later dispatches of the same request
    public static final String ATTRIBUTE = RequestIdFilter.class.getName() + ".requestId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Object kept = request.getAttribute(ATTRIBUTE);
        String requestId = kept instanceof String id ? id : RequestIds.orGenerate(request.getHeader(RequestIds.HEADER));
        request.setAttribute(ATTRIBUTE, requestId);
        response.setHeader(RequestIds.HEADER, requestId);

        String previous = ThreadContext.get(RequestIds.THREAD_CONTEXT_KEY);
        ThreadContext.put(RequestIds.THREAD_CONTEXT_KEY, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            if (previous == null) {
                ThreadContext.remove(RequestIds.THREAD_CONTEXT_KEY);
            } else {
                ThreadContext.put(RequestIds.THREAD_CONTEXT_KEY, previous);
            }
        }
    }

    // Error and async dispatches log too, so they get the ID of their request
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }
}
