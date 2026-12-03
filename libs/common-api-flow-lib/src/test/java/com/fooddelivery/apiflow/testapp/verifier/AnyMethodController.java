package com.fooddelivery.apiflow.testapp.verifier;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller with a mapping that accepts any HTTP method, which one declared route of any method is enough to cover.
 */
@RestController
public class AnyMethodController {

    @RequestMapping("/any")
    public String any() {
        return "any";
    }
}
