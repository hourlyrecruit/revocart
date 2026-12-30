package com.revocart.payment.client;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.payment.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.UUID;

@Component
public class OrderInternalClient {

    private final RestClient client;

    public OrderInternalClient(
            @Value("${revocart.services.order-url:http://localhost:8086}") String baseUrl,
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken,
            @Value("${revocart.http.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${revocart.http.read-timeout-ms:8000}") int readTimeoutMs) {
        org.springframework.http.client.SimpleClientHttpRequestFactory factory =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        this.client = RevocartRestClients.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    public Map<String, Object> getOrder(UUID orderId) {
        try {
            Map<String, Object> body = client.get()
                    .uri("/internal/v1/orders/{id}", orderId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (body == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
            }
            return body;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ORDER_SERVICE_ERROR", "Unable to load order details.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ORDER_SERVICE_UNAVAILABLE",
                    "Order service is currently unavailable.");
        }
    }

    public void cancelOrder(UUID orderId, String reason) {
        try {
            client.post()
                    .uri("/internal/v1/orders/{id}/cancel", orderId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("reason", reason == null ? "" : reason))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ORDER_CANCELLATION_FAILED",
                    "Payment failure could not cancel the order.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ORDER_SERVICE_UNAVAILABLE",
                    "Order service is currently unavailable.");
        }
    }

    public void confirmOrderPayment(UUID orderId, UUID paymentId, String paymentReference, UUID actorId) {
        try {
            client.post()
                    .uri("/internal/v1/orders/{id}/payment-confirmed", orderId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "actorId", actorId.toString(),
                            "paymentId", paymentId.toString(),
                            "paymentReference", paymentReference
                    ))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ORDER_CONFIRMATION_FAILED",
                    "Payment could not be confirmed against the order.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ORDER_SERVICE_UNAVAILABLE",
                    "Order service is currently unavailable.");
        }
    }
}
