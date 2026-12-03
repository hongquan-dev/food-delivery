package com.fooddelivery.apiflow.testapp.verifier;

import com.fooddelivery.apiflow.request.ApiRequest;

/**
 * Validator bean of the {@code ApiRouteVerifierTest} application, with valid and invalid method signatures.
 */
public class OrderValidator {

    public void validateCreate(ApiRequest request) {
    }

    public boolean check(ApiRequest request) {
        return true;
    }

    public Boolean checkBoxed(ApiRequest request) {
        return Boolean.TRUE;
    }

    public String wrongReturn(ApiRequest request) {
        return "";
    }

    public void wrongParam(String request) {
    }
}
