package com.fooddelivery.apiflow.testapp.verifier;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller under {@code /internal}, never declared in the routes files: the tests exclude it or expect it to be
 * reported.
 */
@RestController
public class InternalController {

    @GetMapping("/internal/ping")
    public String ping() {
        return "pong";
    }
}
