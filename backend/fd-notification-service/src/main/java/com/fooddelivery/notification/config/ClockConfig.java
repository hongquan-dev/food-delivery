package com.fooddelivery.notification.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Source of the current time of the service: when a notification is created or read, when an event was processed,
 * and the cutoff of the cleanup job. Injected instead of calling {@code Instant.now()} directly, so tests can pass a
 * fixed clock.
 */
@Configuration
public class ClockConfig {

    // UTC: every stored time is an Instant in a TIMESTAMPTZ column, so the zone of the server does not matter
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
