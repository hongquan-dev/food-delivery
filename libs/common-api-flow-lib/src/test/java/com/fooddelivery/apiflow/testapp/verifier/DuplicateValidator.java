package com.fooddelivery.apiflow.testapp.verifier;

import com.fooddelivery.apiflow.request.ApiRequest;

/**
 * Validator registered as two beans, which makes it ambiguous.
 */
public class DuplicateValidator {

    public void validate(ApiRequest request) {
    }
}
