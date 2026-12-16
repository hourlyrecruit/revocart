package com.revocart.reporting.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI serviceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("RevoCart Reporting & Analytics Service")
                        .version("v1")
                        .description("Module 10: admin reporting and analytics aggregated from owning-service internal statistics endpoints"));
    }
}
