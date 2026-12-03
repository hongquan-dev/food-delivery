package com.fooddelivery.apiflow.validation;

import com.fooddelivery.apiflow.request.ApiRequest;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.web.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests of {@link ResolvedValidator} calling the methods of {@link SampleValidator} by reflection.
 */
class ResolvedValidatorTest {

    public static class SampleValidator {
        private ApiRequest seen;

        public void passes(ApiRequest request) {
            seen = request;
        }

        public boolean accepts(ApiRequest request) {
            return true;
        }

        public boolean refuses(ApiRequest request) {
            return false;
        }

        public Boolean answersNull(ApiRequest request) {
            return null;
        }

        public Boolean answersTrue(ApiRequest request) {
            return Boolean.TRUE;
        }

        public void throwsBusinessException(ApiRequest request) {
            throw BusinessException.ofField(ApiStatus.BAD_REQUEST, "INVALID_NAME", "name", "must not be blank");
        }

        public void throwsCheckedException(ApiRequest request) throws IOException {
            throw new IOException("disk");
        }

        public void throwsError(ApiRequest request) {
            throw new AssertionError("boom");
        }
    }

    private final SampleValidator bean = new SampleValidator();
    private final ApiRequest request = new ApiRequest(new MockHttpServletRequest(), Map.of(), "");

    private ResolvedValidator validator(String methodName) throws NoSuchMethodException {
        return new ResolvedValidator(bean, SampleValidator.class.getMethod(methodName, ApiRequest.class));
    }

    @Test
    void voidValidatorPassesWhenItReturnsAndReceivesTheRequest() throws Exception {
        assertThat(validator("passes").validate(request)).isTrue();
        assertThat(bean.seen).isSameAs(request);
    }

    @Test
    void booleanValidatorResultIsReturned() throws Exception {
        assertThat(validator("accepts").validate(request)).isTrue();
        assertThat(validator("refuses").validate(request)).isFalse();
        assertThat(validator("answersTrue").validate(request)).isTrue();
    }

    @Test
    void boxedNullCountsAsFalse() throws Exception {
        assertThat(validator("answersNull").validate(request)).isFalse();
    }

    @Test
    void businessExceptionIsRethrownUnwrapped() throws NoSuchMethodException {
        ResolvedValidator validator = validator("throwsBusinessException");

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> {
                    BusinessException exception = (BusinessException) e;
                    assertThat(exception.getCode()).isEqualTo("INVALID_NAME");
                    assertThat(exception.getErrors()).hasSize(1);
                });
    }

    @Test
    void checkedExceptionIsRethrownUnwrapped() throws NoSuchMethodException {
        ResolvedValidator validator = validator("throwsCheckedException");

        assertThatThrownBy(() -> validator.validate(request)).isInstanceOf(IOException.class).hasMessage("disk");
    }

    // Only exceptions are unwrapped; an Error stays inside the InvocationTargetException
    @Test
    void errorStaysWrapped() throws NoSuchMethodException {
        ResolvedValidator validator = validator("throwsError");

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOf(InvocationTargetException.class)
                .cause().isInstanceOf(AssertionError.class).hasMessage("boom");
    }
}
