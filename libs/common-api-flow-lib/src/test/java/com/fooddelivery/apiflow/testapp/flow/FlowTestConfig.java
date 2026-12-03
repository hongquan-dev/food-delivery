package com.fooddelivery.apiflow.testapp.flow;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Spring MVC application of {@code ApiFlowEndToEndTest}, used with the auto-configurations of the library and of
 * common-web-lib.
 *
 * <p>Like Spring Boot, it maps {@code /**} to static resources, so a path without controller still reaches the
 * interceptor with a non-controller handler.
 */
@Configuration
@EnableWebMvc
@Import({ItemController.class, ItemValidator.class})
public class FlowTestConfig implements WebMvcConfigurer {

    @Bean
    public JsonMapper jsonMapper() {
        return JsonMapper.builder().findAndAddModules().build();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**").addResourceLocations("classpath:/static/");
    }
}
