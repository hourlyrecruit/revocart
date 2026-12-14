package com.revocart.payment.config;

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
                        .title("RevoCart Payment & Financial Settlement Service")
                        .version("v1")
                        .description("Module 07: Razorpay gateway integration, webhooks, refunds, reconciliation, and partner payout records"));
    }
}
