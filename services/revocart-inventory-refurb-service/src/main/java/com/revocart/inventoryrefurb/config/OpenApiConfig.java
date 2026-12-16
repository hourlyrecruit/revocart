package com.revocart.inventoryrefurb.config;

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
                        .title("RevoCart Inventory & Refurbishment Quality Service")
                        .version("v1")
                        .description("Module 04: RevoCart-owned inventory, supplier stock receipt, acquired used-device tracking, inspection, refurbishment, quality approval and availability"));
    }
}
