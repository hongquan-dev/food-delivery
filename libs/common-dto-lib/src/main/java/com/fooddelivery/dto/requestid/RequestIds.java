package com.fooddelivery.dto.requestid;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The request ID that every log line of a request carries, in every service it goes through: the gateway gives each
 * request one, the services read it from the {@value #HEADER} header (HTTP) or the {@code x-request-id} metadata
 * (gRPC) and put it into the Log4j2 {@code ThreadContext} under {@value #THREAD_CONTEXT_KEY}.
 *
 * <p>Lives in common-dto-lib, which has no dependency, so the gateway (WebFlux), the HTTP filter of the services
 * ({@code RequestIdFilter} of common-web-lib) and the gRPC interceptors of the backend apply one rule.
 */
public final class RequestIds {

    // HTTP header of the request ID, also returned on every response; gRPC uses the same name in lowercase
    public static final String HEADER = "X-Request-Id";

    // Key in the Log4j2 ThreadContext, printed by the log pattern as %X{requestId}
    public static final String THREAD_CONTEXT_KEY = "requestId";

    // 1-64 letters, digits, '.', '_' or '-', e.g. a UUID; anything else could forge or break log lines
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private RequestIds() {
    }

    // True if the value can be used as a request ID as it is; false for null
    public static boolean isValid(String requestId) {
        return requestId != null && VALID.matcher(requestId).matches();
    }

    // The received ID if it is valid, otherwise a new one, e.g. null -> "3f2a9c1e-7b4d-4e0a-9f1c-2d6e8b5a7c30"
    public static String orGenerate(String received) {
        return isValid(received) ? received : UUID.randomUUID().toString();
    }
}
