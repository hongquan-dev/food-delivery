package com.fooddelivery.restaurant.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests of {@link ReviewNoteRequest#normalized()}: the note is trimmed, a null note stays null.
 */
class ReviewNoteRequestTest {

    @Test
    void noteIsTrimmed() {
        assertThat(new ReviewNoteRequest("\t Ảnh mờ \n").normalized().note()).isEqualTo("Ảnh mờ");
    }

    @Test
    void nullNoteStaysNull() {
        assertThat(new ReviewNoteRequest(null).normalized().note()).isNull();
    }
}
