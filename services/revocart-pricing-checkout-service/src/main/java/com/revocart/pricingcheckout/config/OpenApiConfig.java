package com.revocart.pricingcheckout.config;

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
                        .title("RevoCart Pricing, Promotions & Checkout Service")
                        .version("v1")
                        .description("Module 05: Retail pricing rules, coupons, cashback, buyer cart, and checkout Saga coordination"));
    }
}
