package com.fooddelivery.apiflow.testapp.verifier;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller of the {@code ApiRouteVerifierTest} application. Its variable is named {@code orderId} while the routes
 * files use {@code {id}}, to check that variable names are ignored when matching.
 */
@RestController
public class OrderController {

    @GetMapping("/orders")
    public String list() {
        return "list";
    }

    @PostMapping("/orders")
    public String create() {
        return "create";
    }

    @GetMapping("/orders/{orderId}")
    public String get(@PathVariable String orderId) {
        return orderId;
    }
}
