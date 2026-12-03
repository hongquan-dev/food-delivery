package com.fooddelivery.apiflow.testapp.verifier;

import com.fooddelivery.apiflow.request.ApiRequest;

// Package-private validator bean with a public method: its method cannot be invoked by reflection from another
// package, so ApiRouteVerifier rejects it at startup
class HiddenValidator {

    public void validate(ApiRequest request) {
    }
}
