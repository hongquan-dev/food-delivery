package com.fooddelivery.event;

/**
 * Thrown by {@link EventJson#read} when a message cannot be read as the expected event: the value is not JSON, a
 * required field is missing or has the wrong type, or {@code eventType} is not the expected one.
 *
 * <p>Reading the same message again gives the same result, so a consumer treats it as <b>not retryable</b>: its error
 * handler sends the message straight to the dead letter topic ({@link Topics#deadLetter}) and goes on with the next
 * one. Any other exception is retried (see {@code docs/kafka-conventions.md}).
 */
public class InvalidEventException extends RuntimeException {

    public InvalidEventException(String message) {
        super(message);
    }

    public InvalidEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
