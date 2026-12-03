package com.fooddelivery.apiflow.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Path of a request as written in {@code api-routes.xml} and in the controller mappings, used at request time to look
 * up the route.
 */
public final class RequestPaths {

    private RequestPaths() {}

    // Request URI without the servlet context path, e.g. "/api/items/5" -> "/items/5" when
    // server.servlet.context-path=/api. Not URL-decoded, like getRequestURI
    public static String withinApplication(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath == null || contextPath.isEmpty() || !uri.startsWith(contextPath)) {
            return uri;
        }
        return uri.substring(contextPath.length());
    }
}
