package com.revocart.catalogsearch.config;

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
                        .title("RevoCart Product Catalog & Search Service")
                        .version("v1")
                        .description("Module 03: Categories, brands, models, NEW/REFURBISHED product catalog, and derived Elasticsearch discovery"));
    }
}
