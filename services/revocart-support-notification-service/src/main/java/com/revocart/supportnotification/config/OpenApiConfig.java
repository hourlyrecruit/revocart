package com.revocart.supportnotification.config;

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
                        .title("RevoCart Customer Support & Notification Service")
                        .version("v1")
                        .description("Module 09: Support tickets, queues, escalations, SLAs, and multi-channel email/SMS/web notification delivery"));
    }
}
