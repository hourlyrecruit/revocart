package com.revocart.pricingcheckout.client;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.pricingcheckout.exception.ApiException;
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
public class InventoryInternalClient {

    private final RestClient client;

    public InventoryInternalClient(
            @Value("${revocart.services.inventory-url:http://localhost:8084}") String baseUrl,
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.client = RevocartRestClients.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    public Map<String, Object> availability(UUID catalogProductId) {
        try {
            Map<String, Object> body = client.get()
                    .uri("/internal/v1/inventory/availability/{id}", catalogProductId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (body == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "INVENTORY_SERVICE_ERROR",
                        "Inventory availability could not be loaded.");
            }
            return body;
        } catch (RestClientResponseException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "INVENTORY_SERVICE_ERROR",
                    "Inventory availability could not be loaded.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE",
                    "Inventory service is currently unavailable.");
        }
    }

    public Map<String, Object> reserve(Map<String, Object> request) {
        try {
            Map<String, Object> body = client.post()
                    .uri("/internal/v1/inventory/reservations")
                    .body(request)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (body == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "INVENTORY_SERVICE_ERROR",
                        "Inventory reservation could not be created.");
            }
            return body;
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 409) {
                throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                        "Requested quantity is not available in stock.");
            }
            if (status == 400) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVENTORY_RESERVATION_REJECTED",
                        "Inventory service rejected the reservation request.");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "INVENTORY_SERVICE_ERROR",
                    "Inventory reservation could not be created.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE",
                    "Inventory service is currently unavailable.");
        }
    }

    public void release(String reservationReference, String reason) {
        try {
            client.post()
                    .uri("/internal/v1/inventory/reservations/{reference}/release", reservationReference)
                    .body(Map.of("reason", reason == null ? "Checkout failed." : reason))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return;
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "INVENTORY_SERVICE_ERROR",
                    "Inventory reservation could not be released.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE",
                    "Inventory service is currently unavailable.");
        }
    }
}
