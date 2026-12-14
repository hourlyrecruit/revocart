package com.revocart.operations.config;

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
                        .title("RevoCart Repair, Store & Workforce Operations Service")
                        .version("v1")
                        .description("Module 08: Repair booking/diagnosis/estimates, store master data, and internal workforce schedules/assignments"));
    }
}
