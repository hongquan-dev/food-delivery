package com.fooddelivery.apiflow.testapp.verifier;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Second controller of the {@code ApiRouteVerifierTest} application, e.g. named by a {@code <controller>} that does
 * not handle the route.
 */
@RestController
public class OtherController {

    @GetMapping("/other")
    public String other() {
        return "other";
    }
}
