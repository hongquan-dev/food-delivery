package com.fooddelivery.apiflow.exception;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests of {@link ApiFlowConfigException}: message, routes location and the copied list of errors.
 */
class ApiFlowConfigExceptionTest {

    @Test
    void messageListsEveryError() {
        ApiFlowConfigException exception = new ApiFlowConfigException("api-routes.xml",
                List.of("[GET] /a: first", "[POST] /b: second"));

        assertThat(exception).hasMessage("Invalid API routes config 'api-routes.xml':\n - [GET] /a: first\n"
                + " - [POST] /b: second");
    }

    @Test
    void errorsAreAReadOnlyCopy() {
        List<String> errors = new ArrayList<>(List.of("[GET] /a: first"));
        ApiFlowConfigException exception = new ApiFlowConfigException("api-routes.xml", errors);

        errors.add("[GET] /b: added later");

        assertThat(exception.getErrors()).containsExactly("[GET] /a: first");
        assertThatThrownBy(() -> exception.getErrors().add("x")).isInstanceOf(UnsupportedOperationException.class);
    }
}
