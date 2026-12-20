package com.fooddelivery.event;

/**
 * Names of the Kafka topics between the services, part of the contract like the event records: the producer declares
 * the topic and writes to it, consumers subscribe to it, so both must use the same name.
 *
 * <p>Rules (see {@code docs/kafka-conventions.md}): one topic per domain, named {@code <domain>.events.v<n>}; the
 * service that owns the domain declares it with a {@code NewTopic} bean; every event type of the domain goes to the
 * same topic, told apart by the {@link EventHeaders#EVENT_TYPE} header, so the events of one object keep their order.
 */
public final class Topics {

    // Events of the restaurants, owned by fd-restaurant-service; key = restaurant ID, e.g. RestaurantSubmittedForReview
    public static final String RESTAURANT_EVENTS = "restaurant.events.v1";

    private Topics() {
    }

    /**
     * Name of the dead letter topic where one consumer puts the messages of a topic it cannot read, declared by that
     * consumer: {@code <topic>.<consumer>.DLT}.
     *
     * @param topic    source topic, e.g. {@link #RESTAURANT_EVENTS}
     * @param consumer short name of the consuming service, lowercase letters only, e.g. {@code "notification"}
     * @return e.g. {@code "restaurant.events.v1.notification.DLT"}
     * @throws IllegalArgumentException if {@code topic} is {@code null} or blank, or {@code consumer} is not lowercase
     *                                  letters
     */
    public static String deadLetter(String topic, String consumer) {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("Topic cannot be null or blank");
        }
        if (consumer == null || !consumer.matches("[a-z]+")) {
            throw new IllegalArgumentException("Consumer must be lowercase letters, e.g. \"notification\": " + consumer);
        }
        return topic + "." + consumer + ".DLT";
    }
}
