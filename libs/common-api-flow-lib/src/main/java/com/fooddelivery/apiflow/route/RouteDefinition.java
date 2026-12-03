package com.fooddelivery.apiflow.route;

import com.fooddelivery.apiflow.validation.ResolvedValidator;
import com.fooddelivery.dto.auth.UserRole;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPattern;
import tools.jackson.databind.JsonNode;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * One {@code <route>} of api-routes.xml after parsing and validation, as used at request time.
 *
 * <p>Created by {@link ApiRegistry}. The validator is filled in later by {@link ApiRouteVerifier} at startup
 * ({@link #getResolvedValidator()} stays {@code null} for routes without a {@code <validator>}).
 */
public class RouteDefinition {
    // Upper-case HTTP method, e.g. "POST"
    private final String method;
    // Path as written in the XML, e.g. "/orders/{id}/items"
    private final String path;
    private final PathPattern pathPattern;
    // Raw "<full class name>.<method name>" from the XML, null if none
    private final String validator;
    // Classpath location of the JSON Schema, null if none
    private final String schemaPath;
    // Parsed JSON Schema, loaded once at startup; null if none
    private final JsonNode schema;
    // <controller> from the XML, simple or full class name, e.g. "OrderController"; null if none.
    // Matching to controllers is done by method + path; ApiRouteVerifier then checks the match is in this class
    private final String controllerName;
    // Roles allowed to call the route, from <roles>; empty if the route has no <roles> and any caller may call it
    private final Set<UserRole> roles;

    private ResolvedValidator resolvedValidator;

    // Route open to any caller, without <roles>
    public RouteDefinition(String method, String path, PathPattern pathPattern, String validator, String schemaPath,
                           JsonNode schema, String controllerName) {
        this(method, path, pathPattern, validator, schemaPath, schema, controllerName, Set.of());
    }

    public RouteDefinition(String method, String path, PathPattern pathPattern, String validator, String schemaPath,
                           JsonNode schema, String controllerName, Set<UserRole> roles) {
        this.method = method;
        this.path = path;
        this.pathPattern = pathPattern;
        this.validator = validator;
        this.schemaPath = schemaPath;
        this.schema = schema;
        this.controllerName = controllerName;
        // Not Set.copyOf: its contains(null) throws, and an unknown role header is checked as null
        this.roles = roles.isEmpty() ? Collections.emptySet()
                : Collections.unmodifiableSet(EnumSet.copyOf(roles));
    }

    // Variables of <path> with their values in the request, e.g. /orders/{id} + /orders/7 -> {id=7}.
    // Names come from the XML (not from the controller mapping); empty map if the path does not match
    public Map<String, String> extractPathVariables(String requestPath) {
        PathPattern.PathMatchInfo matchInfo = pathPattern.matchAndExtract(PathContainer.parsePath(requestPath));
        return matchInfo == null ? Map.of() : matchInfo.getUriVariables();
    }

    public String getMethod() { return method; }
    public String getPath() { return path; }
    public String getValidator() { return validator; }
    public String getSchemaPath() { return schemaPath; }
    public JsonNode getSchema() { return schema; }
    public String getControllerName() { return controllerName; }
    public Set<UserRole> getRoles() { return roles; }
    public ResolvedValidator getResolvedValidator() { return resolvedValidator; }
    // Package-private: only ApiRouteVerifier sets it, once, during startup
    void setResolvedValidator(ResolvedValidator resolvedValidator) { this.resolvedValidator = resolvedValidator; }
}
