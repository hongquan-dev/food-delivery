package com.fooddelivery.restaurant.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Source of the current time for the review dates of a restaurant ({@code submitted_at}, {@code reviewed_at}).
 * Injected instead of calling {@code LocalDateTime.now()} directly, so tests can pass a fixed clock.
 */
@Configuration
public class ClockConfig {

    // System clock in the server's zone, like LocalDateTime.now() in the entity callbacks, so every stored time of a
    // restaurant is in the same zone
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
