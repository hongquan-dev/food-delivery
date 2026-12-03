package com.fooddelivery.apiflow.testapp.verifier;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/**
 * Spring MVC application checked by {@code ApiRouteVerifierTest}: the controllers of this package and the validator
 * beans, without the API flow auto-configuration (the test creates the verifier itself).
 */
@Configuration
@EnableWebMvc
@Import({OrderController.class, OtherController.class, IdleController.class, AnyMethodController.class,
        InternalController.class, CheckController.class})
public class VerifierTestConfig {

    @Bean
    public OrderValidator orderValidator() {
        return new OrderValidator();
    }

    @Bean
    public DuplicateValidator firstDuplicateValidator() {
        return new DuplicateValidator();
    }

    @Bean
    public DuplicateValidator secondDuplicateValidator() {
        return new DuplicateValidator();
    }

    @Bean
    HiddenValidator hiddenValidator() {
        return new HiddenValidator();
    }
}
