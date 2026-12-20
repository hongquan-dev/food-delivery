package com.fooddelivery.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of {@link Topics#deadLetter}, the naming rule of the dead letter topics.
 */
class TopicsTest {

    @Test
    void deadLetterAppendsTheConsumerAndDlt() {
        assertThat(Topics.deadLetter(Topics.RESTAURANT_EVENTS, "notification"))
                .isEqualTo("restaurant.events.v1.notification.DLT");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void deadLetterRejectsAMissingTopic(String topic) {
        assertThatThrownBy(() -> Topics.deadLetter(topic, "notification"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"Notification", "fd-notification-service", "notification.v2", " notification"})
    void deadLetterRejectsAConsumerThatIsNotLowercaseLetters(String consumer) {
        assertThatThrownBy(() -> Topics.deadLetter(Topics.RESTAURANT_EVENTS, consumer))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
