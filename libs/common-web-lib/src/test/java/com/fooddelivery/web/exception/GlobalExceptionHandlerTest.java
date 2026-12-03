package com.fooddelivery.web.exception;

import com.fooddelivery.dto.response.ApiResponse;
import com.fooddelivery.dto.response.ApiStatus;
import com.fooddelivery.dto.response.FieldErrorDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests of {@link GlobalExceptionHandler}. Spring MVC (and so MockMvc) is not on this module's classpath, so each
 * exception is dispatched the way Spring MVC does it: {@link ExceptionHandlerMethodResolver} picks the
 * {@code @ExceptionHandler} method, which is then invoked, and its response is serialized with Jackson. The current
 * request is bound through {@link RequestContextHolder} so the error body gets a {@code path}.
 */
class GlobalExceptionHandlerTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().findAndAddModules().build();

    private static final String PATH = "/orders/7";

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private final ExceptionHandlerMethodResolver resolver =
            new ExceptionHandlerMethodResolver(GlobalExceptionHandler.class);

    @BeforeEach
    void bindRequest() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(
                new MockHttpServletRequest("POST", PATH)));
    }

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    // A service's own @RestControllerAdvice must win for the exceptions it handles
    @Test
    void isControllerAdviceWithLowestPrecedence() {
        assertThat(GlobalExceptionHandler.class).hasAnnotation(RestControllerAdvice.class);
        assertThat(GlobalExceptionHandler.class.getAnnotation(Order.class).value())
                .isEqualTo(Ordered.LOWEST_PRECEDENCE);
    }

    @Test
    void businessExceptionGivesItsStatusCodeAndMessage() throws Exception {
        ResponseEntity<ApiResponse<Void>> response = handle(new BusinessException(ApiStatus.NOT_FOUND,
                "PRODUCT_NOT_FOUND", "Product 7 not found"));

        assertError(response, 404, "PRODUCT_NOT_FOUND", "Product 7 not found");
        assertThat(json(response).has("errors")).isFalse();
    }

    @Test
    void businessExceptionWithFieldErrorsGives400WithErrors() throws Exception {
        ResponseEntity<ApiResponse<Void>> response = handle(new BusinessException(ApiStatus.BAD_REQUEST, "INVALID_FOOD",
                "Invalid food", List.of(new FieldErrorDetail("price", "must be > 0"),
                new FieldErrorDetail("name", "must not be blank"))));

        assertError(response, 400, "INVALID_FOOD", "Invalid food");
        JsonNode errors = json(response).get("errors");
        assertThat(errors).hasSize(2);
        assertThat(errors.get(0).get("field").asString()).isEqualTo("price");
        assertThat(errors.get(0).get("message").asString()).isEqualTo("must be > 0");
        assertThat(errors.get(1).get("field").asString()).isEqualTo("name");
    }

    @Test
    void businessExceptionOfFieldGivesOneFieldError() throws Exception {
        ResponseEntity<ApiResponse<Void>> response = handle(BusinessException.ofField(ApiStatus.CONFLICT,
                "USER_ALREADY_EXISTS", "username", "Username already taken"));

        assertError(response, 409, "USER_ALREADY_EXISTS", "Username already taken");
        assertThat(response.getBody().errors())
                .containsExactly(new FieldErrorDetail("username", "Username already taken"));
    }

    @Test
    void businessExceptionWithoutCodeOrMessageUsesStatusDefaults() throws Exception {
        assertError(handle(new BusinessException(ApiStatus.FORBIDDEN, null)), 403, "FORBIDDEN", "Forbidden");
        assertError(handle(new BusinessException(ApiStatus.UNAUTHORIZED, " ", " ")), 401, "UNAUTHORIZED",
                "Unauthorized");
    }

    @Test
    void businessException5xxKeepsItsStatus() throws Exception {
        assertError(handle(new BusinessException(ApiStatus.SERVICE_UNAVAILABLE, "PAYMENT_DOWN", "Try later")), 503,
                "PAYMENT_DOWN", "Try later");
    }

    @Test
    void methodNotAllowedGives405WithAllowHeader() throws Exception {
        ResponseEntity<ApiResponse<Void>> response = handle(new HttpRequestMethodNotSupportedException("DELETE",
                List.of("GET", "POST")));

        assertError(response, 405, "METHOD_NOT_ALLOWED", "Method Not Allowed");
        assertThat(response.getHeaders().getAllow()).containsExactlyInAnyOrder(HttpMethod.GET, HttpMethod.POST);
    }

    @Test
    void unsupportedMediaTypeGives415() throws Exception {
        assertError(handle(new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN,
                List.of(MediaType.APPLICATION_JSON), HttpMethod.POST)), 415, "UNSUPPORTED_MEDIA_TYPE",
                "Unsupported Media Type");
    }

    @Test
    void unreadableBodyGives400WithoutParserDetails() throws Exception {
        ResponseEntity<ApiResponse<Void>> response = handle(new HttpMessageNotReadableException(
                "JSON parse error: Unexpected character at line 1", new MockHttpInputMessage(new byte[0])));

        assertError(response, 400, "BAD_REQUEST", "Bad Request");
        assertThat(MAPPER.writeValueAsString(response.getBody())).doesNotContain("JSON parse error");
    }

    @Test
    void typeMismatchGives400() throws Exception {
        assertError(handle(new TypeMismatchException("abc", Long.class)), 400, "BAD_REQUEST", "Bad Request");
    }

    @Test
    void methodArgumentTypeMismatchGives400() throws Exception {
        MethodParameter parameter = new MethodParameter(Endpoints.class.getDeclaredMethod("get", Long.class), 0);

        assertError(handle(new MethodArgumentTypeMismatchException("abc", Long.class, "id", parameter,
                new NumberFormatException("For input string: \"abc\""))), 400, "BAD_REQUEST", "Bad Request");
    }

    @Test
    void missingRequestParameterGives400() throws Exception {
        assertError(handle(new MissingServletRequestParameterException("page", "int")), 400, "BAD_REQUEST",
                "Bad Request");
    }

    // Documented: Spring errors get only the status' default code/message, so bean validation field errors are
    // not copied into "errors"
    @Test
    void methodArgumentNotValidGives400WithDefaultMessage() throws Exception {
        MethodParameter parameter = new MethodParameter(Endpoints.class.getDeclaredMethod("create", Food.class), 0);
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Food(), "food");
        bindingResult.rejectValue("name", "NotBlank", "must not be blank");

        ResponseEntity<ApiResponse<Void>> response = handle(new MethodArgumentNotValidException(parameter,
                bindingResult));

        assertError(response, 400, "BAD_REQUEST", "Bad Request");
        assertThat(json(response).has("errors")).isFalse();
    }

    @Test
    void responseStatusExceptionKeepsStatusButNotReason() throws Exception {
        ResponseEntity<ApiResponse<Void>> response = handle(new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Row 7 missing in table secret_orders"));

        assertError(response, 404, "NOT_FOUND", "Not Found");
        assertThat(MAPPER.writeValueAsString(response.getBody())).doesNotContain("secret_orders");
    }

    @Test
    void payloadTooLargeGives413() throws Exception {
        assertError(handle(new MaxUploadSizeExceededException(1024)), 413, "PAYLOAD_TOO_LARGE", "Payload Too Large");
    }

    @Test
    void asyncTimeoutGives503() throws Exception {
        assertError(handle(new AsyncRequestTimeoutException()), 503, "SERVICE_UNAVAILABLE", "Service Unavailable");
    }

    // 406 and 418 are not in ApiStatus, so they fall back to the generic 400
    @Test
    void unknown4xxStatusFallsBackTo400() throws Exception {
        assertError(handle(new HttpMediaTypeNotAcceptableException(List.of(MediaType.APPLICATION_JSON))), 400,
                "BAD_REQUEST", "Bad Request");
        assertError(handle(new ResponseStatusException(HttpStatus.I_AM_A_TEAPOT)), 400, "BAD_REQUEST",
                "Bad Request");
    }

    @Test
    void unknown5xxStatusFallsBackTo500() throws Exception {
        assertError(handle(new ErrorResponseException(HttpStatus.NOT_IMPLEMENTED)), 500, "INTERNAL_ERROR",
                "Internal Server Error");
    }

    // 3xx is not an error status ApiStatus knows, so "anything else" -> 500
    @Test
    void redirectStatusFallsBackTo500() throws Exception {
        assertError(handle(new ResponseStatusException(HttpStatus.FOUND)), 500, "INTERNAL_ERROR",
                "Internal Server Error");
    }

    // Regression: a 2xx status used to reach generateErrorResponse, which threw from inside the exception handler
    @Test
    void successStatusErrorResponseStillGivesAnErrorResponse() throws Exception {
        ResponseEntity<ApiResponse<Void>> response = handle(new ResponseStatusException(HttpStatus.OK));

        assertThat(response.getStatusCode().isError()).isTrue();
        assertThat(response.getBody().success()).isFalse();
    }

    @Test
    void unexpectedExceptionGives500WithoutDetails() throws Exception {
        ResponseEntity<ApiResponse<Void>> response = handle(new IllegalStateException(
                "Connection to jdbc:postgresql://db:5432/orders failed for user admin/s3cr3t"));

        assertError(response, 500, "INTERNAL_ERROR", "Internal Server Error");
        String body = MAPPER.writeValueAsString(response.getBody());
        assertThat(body).doesNotContain("postgresql", "s3cr3t", "IllegalStateException");
        assertThat(response.getHeaders().isEmpty()).isTrue();
    }

    @Test
    void checkedAndNullMessageExceptionsGive500() throws Exception {
        assertError(handle(new SQLException("duplicate key value violates unique constraint")), 500,
                "INTERNAL_ERROR", "Internal Server Error");
        assertError(handle(new NullPointerException()), 500, "INTERNAL_ERROR", "Internal Server Error");
    }

    // Resolves the @ExceptionHandler method like Spring MVC does and invokes it
    @SuppressWarnings("unchecked")
    private ResponseEntity<ApiResponse<Void>> handle(Exception e) throws Exception {
        Method method = resolver.resolveMethod(e);
        assertThat(method).as("@ExceptionHandler for %s", e.getClass().getSimpleName()).isNotNull();
        try {
            return (ResponseEntity<ApiResponse<Void>>) method.invoke(handler, e);
        } catch (InvocationTargetException ex) {
            throw (Exception) ex.getCause();
        }
    }

    // HTTP status, body fields and JSON of an error response, with the request path
    private static void assertError(ResponseEntity<ApiResponse<Void>> response, int status, String code,
                                    String message) {
        assertThat(response.getStatusCode().value()).isEqualTo(status);
        JsonNode json = json(response);
        assertThat(json.get("success").asBoolean()).isFalse();
        assertThat(json.get("status").asInt()).isEqualTo(status);
        assertThat(json.get("code").asString()).isEqualTo(code);
        assertThat(json.get("message").asString()).isEqualTo(message);
        assertThat(json.get("data").isNull()).isTrue();
        assertThat(json.get("path").asString()).isEqualTo(PATH);
        assertThat(json.get("timestamp").isString()).isTrue();
    }

    private static JsonNode json(ResponseEntity<ApiResponse<Void>> response) {
        return MAPPER.valueToTree(response.getBody());
    }

    static class Food {
        private String name;

        public String getName() { return name; }

        public void setName(String name) { this.name = name; }
    }

    // Source of the MethodParameter carried by the argument exceptions
    static class Endpoints {
        void get(Long id) {
        }

        void create(Food food) {
        }
    }
}
