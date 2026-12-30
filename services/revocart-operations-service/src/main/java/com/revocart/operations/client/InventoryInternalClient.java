package com.revocart.operations.client;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.operations.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

@Component
public class InventoryInternalClient {

    private final RestClient client;

    public InventoryInternalClient(
            @Value("${revocart.services.inventory-url:http://localhost:8084}") String baseUrl,
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken,
            @Value("${revocart.http.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${revocart.http.read-timeout-ms:8000}") int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        this.client = RevocartRestClients.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    public Map<String, Object> intakeAcquiredDevice(Map<String, Object> payload) {
        return post("/internal/v1/inventory/acquired-devices", payload, "INVENTORY_INTAKE");
    }

    public Map<String, Object> receiveSupplierStock(Map<String, Object> payload) {
        return post("/internal/v1/inventory/supplier-stock", payload, "SUPPLIER_STOCK");
    }

    private Map<String, Object> post(String path, Map<String, Object> payload, String errorPrefix) {
        try {
            Map<String, Object> body = client.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return body == null ? Map.of() : body;
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 409) {
                throw new ApiException(HttpStatus.CONFLICT, errorPrefix + "_CONFLICT",
                        "Inventory service reported a conflict for this stock entry.");
            }
            if (status == 400) {
                throw new ApiException(HttpStatus.BAD_REQUEST, errorPrefix + "_REJECTED",
                        "Inventory service rejected the stock entry details.");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, errorPrefix + "_SERVICE_ERROR",
                    "Unable to create inventory entry.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE",
                    "Inventory service is currently unavailable.");
        }
    }
}
