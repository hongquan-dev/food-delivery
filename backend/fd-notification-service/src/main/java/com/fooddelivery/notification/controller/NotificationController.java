package com.fooddelivery.notification.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * APIs of the notification service, under {@code /notification}. For now only the health check:
 * {@code GET /notification/health} returns a plain-text message while the service is up.
 */
@RestController
@RequestMapping("/notification")
public class NotificationController {

    // Plain-text message while the service is up
    @GetMapping("/health")
    public String healthCheck() {
        return "Notification Service is running independently on port 8086!";
    }
}
