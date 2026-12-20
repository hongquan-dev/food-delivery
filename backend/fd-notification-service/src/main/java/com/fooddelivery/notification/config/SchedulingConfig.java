package com.fooddelivery.notification.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on Spring's scheduler at startup, so the {@code @Scheduled} methods of this service run. They share one
 * scheduler thread, enough for short periodic jobs.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
