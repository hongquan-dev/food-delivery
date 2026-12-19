package com.fooddelivery.restaurant.validation;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.dto.response.FieldErrorDetail;
import com.fooddelivery.restaurant.common.model.RestaurantStatus;
import com.fooddelivery.web.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Unit tests of {@link AdminRestaurantValidator}, with the query parameter, path ID and JSON body wrapped in an
 * {@link ApiRequest} as the API flow builds it. Each invalid case checks the status, the error code and the field
 * error.
 */
class AdminRestaurantValidatorTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String ID = "17939522302001";

    private final AdminRestaurantValidator validator = new AdminRestaurantValidator();

    @Test
    void listWithoutStatusPasses() {
        assertThatCode(() -> validator.validateList(listRequest(null))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(RestaurantStatus.class)
    void listWithAKnownStatusPasses(RestaurantStatus status) {
        assertThatCode(() -> validator.validateList(listRequest(status.name()))).doesNotThrowAnyException();
    }

    // Names are exact: lowercase and blank are refused rather than guessed
    @ParameterizedTest
    @ValueSource(strings = {"pending", "", "DRAFT"})
    void listWithAnUnknownStatusIsRejected(String status) {
        BusinessException e = rejection(() -> validator.validateList(listRequest(status)));

        assertThat(e.getCode()).isEqualTo("INVALID_RESTAURANT_STATUS");
        assertThat(e.getErrors()).extracting(FieldErrorDetail::field).containsExactly("status");
    }

    @Test
    void decisionWithANumericIdPasses() {
        assertThatCode(() -> validator.validateDecision(request(ID, ""))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-5", "99999999999999999999"})
    void decisionWithAnInvalidIdIsRejected(String id) {
        assertInvalidId(() -> validator.validateDecision(request(id, "")));
    }

    @Test
    void decisionWithNoteAndAValidReasonPasses() {
        assertThatCode(() -> validator.validateDecisionWithNote(request(ID, body("Địa chỉ không rõ"))))
                .doesNotThrowAnyException();
    }

    // The length is checked after trimming
    @Test
    void reasonAtTheLengthLimitPasses() {
        assertThatCode(() -> validator.validateDecisionWithNote(request(ID, body("  " + "a".repeat(1000) + "  "))))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void missingReasonIsRejected(String note) {
        assertInvalidNote(note, "Reason is required");
    }

    @Test
    void tooLongReasonIsRejected() {
        assertInvalidNote("a".repeat(1001), "Reason must be at most 1000 characters");
    }

    // The ID is checked first, so a bad ID is reported even when the reason is also missing
    @Test
    void decisionWithNoteAndAnInvalidIdIsRejectedForTheId() {
        assertInvalidId(() -> validator.validateDecisionWithNote(request("abc", body(null))));
    }

    private void assertInvalidNote(String note, String message) {
        BusinessException e = rejection(() -> validator.validateDecisionWithNote(request(ID, body(note))));

        assertThat(e.getCode()).isEqualTo("INVALID_REVIEW_NOTE");
        assertThat(e.getErrors()).containsExactly(new FieldErrorDetail("note", message));
    }

    private static void assertInvalidId(Executable call) {
        BusinessException e = rejection(call);

        assertThat(e.getCode()).isEqualTo("INVALID_RESTAURANT_ID");
        assertThat(e.getErrors()).extracting(FieldErrorDetail::field).containsExactly("id");
    }

    private static BusinessException rejection(Executable call) {
        BusinessException e = catchThrowableOfType(BusinessException.class, call::execute);
        assertThat(e).as("BusinessException").isNotNull();
        assertThat(e.getStatus()).isEqualTo(ApiStatus.BAD_REQUEST);
        return e;
    }

    private static String body(String note) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("note", note);
        return JSON.writeValueAsString(fields);
    }

    private static ApiRequest listRequest(String status) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/restaurant/admin/restaurants");
        servletRequest.addHeader("X-User-Id", "17939522301002");
        if (status != null) {
            servletRequest.addParameter("status", status);
        }
        return new ApiRequest(servletRequest, Map.of(), "");
    }

    private static ApiRequest request(String id, String body) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("POST",
                "/restaurant/admin/restaurants/" + id + "/reject");
        servletRequest.addHeader("X-User-Id", "17939522301002");
        return new ApiRequest(servletRequest, Map.of("id", id), body);
    }
}
