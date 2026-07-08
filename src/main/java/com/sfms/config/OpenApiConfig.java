package com.sfms.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.Contact;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI sfmsOpenAPI() {
        return new OpenAPI()
                .info(new Info().title("SFMS API - Scholarship and Financial Management System")
                        .description("Backend REST API for the SFMS Application per SRS definitions.")
                        .version("v0.1.0-dev")
                        .contact(new Contact().name("SFMS Engineering Team")));
    }
}