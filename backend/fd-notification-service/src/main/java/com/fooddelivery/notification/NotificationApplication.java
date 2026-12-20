package com.fooddelivery.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the notification service, which owns the notifications shown in the app, e.g. to admins when a
 * restaurant is submitted for review. Listens on port 8086 ({@code server.port} in {@code application.properties}).
 *
 * <p>Every API of the service goes through the API flow of {@code common-api-flow-lib}: it must be declared in
 * {@code api-routes.xml}, the caller's role is checked against the route's {@code <roles>}, its body against the
 * route's JSON Schema, then the route's validator runs before the controller.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class NotificationApplication {
    public static void main(String[] args) {
        SpringApplication.run(NotificationApplication.class, args);
    }
}
