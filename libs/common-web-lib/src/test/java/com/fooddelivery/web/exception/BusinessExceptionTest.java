package com.fooddelivery.web.exception;

import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.dto.response.FieldErrorDetail;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link BusinessException}: its constructors, {@link BusinessException#ofField}, the status check and
 * the defensive copy of the field errors.
 */
class BusinessExceptionTest {

    @Test
    void statusAndMessageConstructorUsesDefaultCodeAndNoErrors() {
        BusinessException e = new BusinessException(ApiStatus.NOT_FOUND, "Product 7 not found");

        assertThat(e.getStatus()).isEqualTo(ApiStatus.NOT_FOUND);
        assertThat(e.getCode()).isNull();
        assertThat(e.getMessage()).isEqualTo("Product 7 not found");
        assertThat(e.getErrors()).isEmpty();
    }

    @Test
    void codeConstructorKeepsCodeWithoutErrors() {
        BusinessException e = new BusinessException(ApiStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product 7 not found");

        assertThat(e.getStatus()).isEqualTo(ApiStatus.NOT_FOUND);
        assertThat(e.getCode()).isEqualTo("PRODUCT_NOT_FOUND");
        assertThat(e.getMessage()).isEqualTo("Product 7 not found");
        assertThat(e.getErrors()).isEmpty();
    }

    @Test
    void fullConstructorKeepsEveryField() {
        List<FieldErrorDetail> errors = List.of(new FieldErrorDetail("price", "must be greater than 0"),
                new FieldErrorDetail("name", "must not be blank"));

        BusinessException e = new BusinessException(ApiStatus.BAD_REQUEST, "INVALID_FOOD", "Invalid food", errors);

        assertThat(e.getStatus()).isEqualTo(ApiStatus.BAD_REQUEST);
        assertThat(e.getCode()).isEqualTo("INVALID_FOOD");
        assertThat(e.getMessage()).isEqualTo("Invalid food");
        assertThat(e.getErrors()).containsExactlyElementsOf(errors);
    }

    @Test
    void nullErrorsBecomeEmptyList() {
        BusinessException e = new BusinessException(ApiStatus.CONFLICT, "NAME_TAKEN", "Name taken", null);

        assertThat(e.getErrors()).isNotNull().isEmpty();
    }

    @Test
    void errorsAreCopiedAndImmutable() {
        List<FieldErrorDetail> errors = new ArrayList<>();
        errors.add(new FieldErrorDetail("name", "already taken"));

        BusinessException e = new BusinessException(ApiStatus.CONFLICT, "NAME_TAKEN", "Name taken", errors);
        errors.add(new FieldErrorDetail("email", "already taken"));

        assertThat(e.getErrors()).containsExactly(new FieldErrorDetail("name", "already taken"));
        assertThatThrownBy(() -> e.getErrors().add(new FieldErrorDetail("x", "y")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    // The message is both the top-level message and the field's message
    @Test
    void ofFieldBuildsSingleFieldError() {
        BusinessException e = BusinessException.ofField(ApiStatus.BAD_REQUEST, "INVALID_PAGE", "page",
                "page must not be 1");

        assertThat(e.getStatus()).isEqualTo(ApiStatus.BAD_REQUEST);
        assertThat(e.getCode()).isEqualTo("INVALID_PAGE");
        assertThat(e.getMessage()).isEqualTo("page must not be 1");
        assertThat(e.getErrors()).containsExactly(new FieldErrorDetail("page", "page must not be 1"));
    }

    @Test
    void nullCodeAndMessageAreKeptAsNull() {
        BusinessException e = new BusinessException(ApiStatus.FORBIDDEN, null, null, List.of());

        assertThat(e.getCode()).isNull();
        assertThat(e.getMessage()).isNull();
        assertThat(e.getErrors()).isEmpty();
    }

    @Test
    void nullStatusIsRejected() {
        assertThatThrownBy(() -> new BusinessException(null, "Boom"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be null");
        assertThatThrownBy(() -> BusinessException.ofField(null, "CODE", "field", "Boom"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @EnumSource(value = ApiStatus.class, names = {"OK", "CREATED", "ACCEPTED"})
    void successStatusIsRejected(ApiStatus status) {
        assertThatThrownBy(() -> new BusinessException(status, "CODE", "Boom"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(String.valueOf(status.value()));
    }

    @ParameterizedTest
    @EnumSource(value = ApiStatus.class, names = {"OK", "CREATED", "ACCEPTED"}, mode = EnumSource.Mode.EXCLUDE)
    void everyErrorStatusIsAccepted(ApiStatus status) {
        assertThat(new BusinessException(status, "Boom").getStatus()).isEqualTo(status);
    }

    // Unchecked, so it rolls back a surrounding @Transactional and needs no throws clause
    @Test
    void isUnchecked() {
        assertThat(new BusinessException(ApiStatus.CONFLICT, "Boom")).isInstanceOf(RuntimeException.class);
    }
}
