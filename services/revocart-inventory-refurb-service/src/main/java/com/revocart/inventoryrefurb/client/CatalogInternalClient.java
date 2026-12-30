package com.revocart.inventoryrefurb.client;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.inventoryrefurb.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.UUID;

@Component
public class CatalogInternalClient {

    private final RestClient client;

    public CatalogInternalClient(
            @Value("${revocart.services.catalog-url:http://localhost:8083}") String baseUrl,
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.client = RevocartRestClients.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    public Map<String, Object> getProduct(UUID productId) {
        try {
            Map<String, Object> body = client.get()
                    .uri("/internal/v1/catalog/products/{id}", productId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (body == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "CATALOG_PRODUCT_NOT_FOUND",
                        "Catalog product was not found.");
            }
            return body;
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 404) {
                throw new ApiException(HttpStatus.NOT_FOUND, "CATALOG_PRODUCT_NOT_FOUND",
                        "Catalog product was not found.");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "CATALOG_SERVICE_ERROR",
                    "Unable to validate the catalog product.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "CATALOG_SERVICE_UNAVAILABLE",
                    "Catalog service is currently unavailable.");
        }
    }

}
