package com.fooddelivery.apiflow.testapp.flow;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.dto.response.FieldErrorDetail;
import com.fooddelivery.web.exception.BusinessException;

import java.util.ArrayList;
import java.util.List;

/**
 * Business validators of {@code routes/flow/flow-routes.xml}, one per validator outcome: passes, throws
 * {@link BusinessException}, returns {@code false}, throws an unexpected exception.
 *
 * <p>Remembers the last {@link ApiRequest} it saw, so the tests can check that the controller receives the same
 * instance. One instance per test context, called by one request at a time.
 */
public class ItemValidator {
    private ApiRequest lastRequest;

    // Body already matches schemas/flow/item.json; only the values are checked here
    public void validateCreate(ApiRequest request) {
        lastRequest = request;
        List<FieldErrorDetail> errors = new ArrayList<>();
        if (request.getBody("name").asString().isBlank()) {
            errors.add(new FieldErrorDetail("name", "must not be blank"));
        }
        if (request.getBody("quantity").asInt() <= 0) {
            errors.add(new FieldErrorDetail("quantity", "must be greater than 0"));
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(ApiStatus.BAD_REQUEST, "INVALID_ITEM", "Item is invalid", errors);
        }
    }

    // False for a non-positive ID, read under the name of the XML path (itemId), not of the controller mapping (id)
    public boolean checkItem(ApiRequest request) {
        lastRequest = request;
        Integer itemId = request.getPathVariable("itemId").asInt();
        return itemId != null && itemId > 0;
    }

    public void explode(ApiRequest request) {
        throw new IllegalStateException("Unexpected validator failure");
    }

    // Last request passed to validateCreate or checkItem, null if none yet
    public ApiRequest lastRequest() {
        return lastRequest;
    }
}
