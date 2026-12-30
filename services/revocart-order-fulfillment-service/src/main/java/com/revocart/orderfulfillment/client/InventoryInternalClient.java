package com.revocart.orderfulfillment.client;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.orderfulfillment.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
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
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.client = RevocartRestClients.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    public void commitReservation(String reservationReference, String reason) {
        if (reservationReference == null || reservationReference.isBlank()) {
            return;
        }
        try {
            client.post()
                    .uri("/internal/v1/inventory/reservations/{reference}/commit", reservationReference)
                    .body(Map.of("reason", reason == null ? "Payment confirmed." : reason))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_CONFLICT",
                    "Inventory reservation could not be committed for this order.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE",
                    "Inventory service is currently unavailable.");
        }
    }

    public void releaseReservation(String reservationReference, String reason) {
        if (reservationReference == null || reservationReference.isBlank()) {
            return;
        }
        try {
            client.post()
                    .uri("/internal/v1/inventory/reservations/{reference}/release", reservationReference)
                    .body(Map.of("reason", reason == null ? "Order cancelled." : reason))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return;
            }
            throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_CONFLICT",
                    "Inventory reservation could not be released for this order.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE",
                    "Inventory service is currently unavailable.");
        }
    }
}
