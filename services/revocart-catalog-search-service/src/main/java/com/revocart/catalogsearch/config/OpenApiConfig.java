package com.revocart.catalogsearch.config;

import com.revocart.common.openapi.OpenApiDescriptionFormatter;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    private static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI serviceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("RevoCart Product Catalog & Search Service")
                        .version("v1")
                        .description("Module 03: Categories, brands, models, NEW/REFURBISHED product catalog, and derived Elasticsearch discovery"))
                .servers(List.of(new Server().url("/")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Paste the access token from POST /api/v1/auth/login")));
    }

    @Bean
    public OperationCustomizer operationDescriptionCustomizer() {
        return (operation, handlerMethod) -> {
            operation.setDescription(OpenApiDescriptionFormatter.toMarkdown(operation.getDescription()));
            return operation;
        };
    }
}
