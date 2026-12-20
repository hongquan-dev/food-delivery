package com.fooddelivery.notification.validation;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.dto.response.FieldErrorDetail;
import com.fooddelivery.web.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Unit tests of {@link NotificationValidator}, with the query parameters and path ID wrapped in an {@link ApiRequest}
 * as the API flow builds it. Each invalid case checks the status, the error code and the field errors.
 */
class NotificationValidatorTest {

    private final NotificationValidator validator = new NotificationValidator();

    @Test
    void listWithoutParametersPasses() {
        assertThatCode(() -> validator.validateList(listRequest(Map.of()))).doesNotThrowAnyException();
    }

    @Test
    void listWithEveryParameterValidPasses() {
        Map<String, String> params = Map.of("size", "20", "before", "17939522308001", "unreadOnly", "true");

        assertThatCode(() -> validator.validateList(listRequest(params))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "50"})
    void listWithSizeAtTheBoundsPasses(String size) {
        assertThatCode(() -> validator.validateList(listRequest(Map.of("size", size)))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "51", "-1", "abc", "1.5", ""})
    void listWithAnInvalidSizeIsRejected(String size) {
        BusinessException e = rejection(Map.of("size", size));

        assertThat(e.getCode()).isEqualTo("INVALID_QUERY_PARAMETERS");
        assertThat(e.getErrors()).extracting(FieldErrorDetail::field).containsExactly("size");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5", "abc", "99999999999999999999", ""})
    void listWithAnInvalidCursorIsRejected(String before) {
        BusinessException e = rejection(Map.of("before", before));

        assertThat(e.getErrors()).extracting(FieldErrorDetail::field).containsExactly("before");
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "true"})
    void listWithABooleanUnreadOnlyPasses(String unreadOnly) {
        assertThatCode(() -> validator.validateList(listRequest(Map.of("unreadOnly", unreadOnly))))
                .doesNotThrowAnyException();
    }

    // Exact values only, so a typo is reported rather than read as false
    @ParameterizedTest
    @ValueSource(strings = {"TRUE", "1", "yes", ""})
    void listWithAnUnreadOnlyThatIsNotTrueOrFalseIsRejected(String unreadOnly) {
        BusinessException e = rejection(Map.of("unreadOnly", unreadOnly));

        assertThat(e.getErrors()).extracting(FieldErrorDetail::field).containsExactly("unreadOnly");
    }

    @Test
    void listReportsEveryInvalidParameterAtOnce() {
        BusinessException e = rejection(Map.of("size", "100", "before", "x", "unreadOnly", "maybe"));

        assertThat(e.getErrors()).extracting(FieldErrorDetail::field)
                .containsExactlyInAnyOrder("size", "before", "unreadOnly");
    }

    @Test
    void idThatIsAPositiveNumberPasses() {
        assertThatCode(() -> validator.validateId(idRequest("17939522308001"))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-5", "99999999999999999999"})
    void invalidIdIsRejected(String id) {
        BusinessException e = catchThrowableOfType(BusinessException.class,
                () -> validator.validateId(idRequest(id)));

        assertThat(e.getStatus()).isEqualTo(ApiStatus.BAD_REQUEST);
        assertThat(e.getCode()).isEqualTo("INVALID_NOTIFICATION_ID");
        assertThat(e.getErrors()).extracting(FieldErrorDetail::field).containsExactly("id");
    }

    private BusinessException rejection(Map<String, String> params) {
        BusinessException e = catchThrowableOfType(BusinessException.class,
                () -> validator.validateList(listRequest(params)));
        assertThat(e).isNotNull();
        assertThat(e.getStatus()).isEqualTo(ApiStatus.BAD_REQUEST);
        return e;
    }

    private static ApiRequest listRequest(Map<String, String> params) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/notification/notifications");
        params.forEach(servletRequest::addParameter);
        return new ApiRequest(servletRequest, Map.of(), "");
    }

    private static ApiRequest idRequest(String id) {
        return new ApiRequest(new MockHttpServletRequest("GET", "/notification/notifications/" + id),
                Map.of("id", id), "");
    }
}
