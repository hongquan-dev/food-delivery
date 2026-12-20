package com.fooddelivery.restaurant.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on Spring's scheduler at startup, so the {@code @Scheduled} methods of {@code OutboxRelay} run. They share
 * one scheduler thread: a relay run and a cleanup run never overlap, which is fine for jobs this short.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
