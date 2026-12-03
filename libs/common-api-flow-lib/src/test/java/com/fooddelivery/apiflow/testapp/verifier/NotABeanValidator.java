package com.fooddelivery.apiflow.testapp.verifier;

import com.fooddelivery.apiflow.request.ApiRequest;

/**
 * Validator with a valid method but never registered as a bean.
 */
public class NotABeanValidator {

    public void validate(ApiRequest request) {
    }
}
