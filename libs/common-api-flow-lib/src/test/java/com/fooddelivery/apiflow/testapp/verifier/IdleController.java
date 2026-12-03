package com.fooddelivery.apiflow.testapp.verifier;

import org.springframework.web.bind.annotation.RestController;

/**
 * Controller without any mapping, to tell a {@code <controller>} that exists but handles nothing apart from a
 * misspelled one.
 */
@RestController
public class IdleController {
}
