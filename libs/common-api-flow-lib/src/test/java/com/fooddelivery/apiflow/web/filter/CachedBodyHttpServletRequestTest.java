package com.fooddelivery.apiflow.web.filter;

import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests of {@link CachedBodyHttpServletRequest} wrapping a {@link MockHttpServletRequest} with a body given directly.
 */
class CachedBodyHttpServletRequestTest {
    private static final String BODY = "{\"name\": \"Phở\"}";

    private static CachedBodyHttpServletRequest cached(String characterEncoding, byte[] body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/items");
        request.setCharacterEncoding(characterEncoding);
        return new CachedBodyHttpServletRequest(request, body);
    }

    @Test
    void inputStreamCanBeReadManyTimes() throws IOException {
        CachedBodyHttpServletRequest request = cached(null, BODY.getBytes(StandardCharsets.UTF_8));

        assertThat(new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8)).isEqualTo(BODY);
        assertThat(new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8)).isEqualTo(BODY);
    }

    @Test
    void readerCanBeReadManyTimesAndMixedWithTheInputStream() throws IOException {
        CachedBodyHttpServletRequest request = cached(null, BODY.getBytes(StandardCharsets.UTF_8));

        try (BufferedReader reader = request.getReader()) {
            assertThat(reader.readLine()).isEqualTo(BODY);
        }
        assertThat(request.getInputStream().readAllBytes()).isEqualTo(BODY.getBytes(StandardCharsets.UTF_8));
        try (BufferedReader reader = request.getReader()) {
            assertThat(reader.readLine()).isEqualTo(BODY);
        }
    }

    @Test
    void inputStreamReportsWhenItIsFinished() throws IOException {
        ServletInputStream inputStream = cached(null, new byte[] {'{', '}'}).getInputStream();

        assertThat(inputStream.isReady()).isTrue();
        assertThat(inputStream.isFinished()).isFalse();
        inputStream.readAllBytes();
        assertThat(inputStream.isFinished()).isTrue();
        assertThat(inputStream.read()).isEqualTo(-1);
    }

    @Test
    void asyncReadingIsNotSupported() {
        ServletInputStream inputStream = cached(null, new byte[0]).getInputStream();

        assertThatThrownBy(() -> inputStream.setReadListener(null)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void bodyIsDecodedAsUtf8WithoutCharset() {
        assertThat(cached(null, BODY.getBytes(StandardCharsets.UTF_8)).getBodyAsString()).isEqualTo(BODY);
    }

    @Test
    void bodyIsDecodedWithTheRequestCharset() throws IOException {
        CachedBodyHttpServletRequest request = cached("ISO-8859-1", BODY.getBytes(StandardCharsets.ISO_8859_1));
        String latin1Body = new String(BODY.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.ISO_8859_1);

        assertThat(request.getBodyAsString()).isEqualTo(latin1Body);
        try (BufferedReader reader = request.getReader()) {
            assertThat(reader.readLine()).isEqualTo(latin1Body);
        }
    }

    @Test
    void readCachedBodyFindsTheWrapperUnderOtherWrappers() {
        CachedBodyHttpServletRequest cached = cached(null, BODY.getBytes(StandardCharsets.UTF_8));

        assertThat(CachedBodyHttpServletRequest.readCachedBody(cached)).isEqualTo(BODY);
        assertThat(CachedBodyHttpServletRequest.readCachedBody(new HttpServletRequestWrapper(cached))).isEqualTo(BODY);
    }

    @Test
    void readCachedBodyOfAnUncachedRequestIsEmpty() {
        assertThat(CachedBodyHttpServletRequest.readCachedBody(new MockHttpServletRequest())).isEmpty();
    }
}
