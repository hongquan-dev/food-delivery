package com.fooddelivery.apiflow.testapp.flow;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.web.handler.ResponseHandler;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * Controller of the {@code ApiFlowEndToEndTest} application. Each endpoint echoes what it received, so the tests can
 * check what the API flow passed through; {@code sameRequest} tells whether the {@link ApiRequest} parameter is the
 * instance the validator checked.
 */
@RestController
public class ItemController {
    private final ItemValidator itemValidator;

    public ItemController(ItemValidator itemValidator) {
        this.itemValidator = itemValidator;
    }

    @GetMapping("/items")
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(ApiRequest request) {
        return ok(Map.of("q", String.valueOf(request.getParam("q").asString())));
    }

    // Reads the body with @RequestBody after the API flow has already read it
    @PostMapping("/items")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body,
                                                                   ApiRequest request) {
        return ok(Map.of("name", body.get("name"), "sameRequest", request == itemValidator.lastRequest()));
    }

    @GetMapping("/items/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> get(ApiRequest request) {
        Map<String, Object> data = new HashMap<>();
        data.put("itemId", request.getPathVariable("itemId").asString());
        data.put("id", request.getPathVariable("id").asString());
        data.put("sameRequest", request == itemValidator.lastRequest());
        return ok(data);
    }

    @PutMapping("/items/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(ApiRequest request) {
        return ok(Map.of("itemId", request.getPathVariable("itemId").asString(),
                "name", request.getBody("name").asString(),
                "sameRequest", request == itemValidator.lastRequest()));
    }

    @DeleteMapping("/items/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delete() {
        return ok(Map.of());
    }

    // Limited to CUSTOMER by <roles>; echoes the caller the gateway would have set
    @GetMapping("/items/mine")
    public ResponseEntity<ApiResponse<Map<String, Object>>> mine(ApiRequest request) {
        return ok(Map.of("userId", request.getUserId().asString(), "role", request.getUserRole().asString()));
    }

    // Excluded from the API flow, so not declared in the routes file
    @GetMapping("/internal/ping/{code}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> ping(ApiRequest request) {
        return ok(Map.of("code", request.getPathVariable("code").asString()));
    }

    private static ResponseEntity<ApiResponse<Map<String, Object>>> ok(Map<String, Object> data) {
        return ResponseHandler.generateResponse(ApiStatus.OK, ApiResponse.success(data));
    }
}
