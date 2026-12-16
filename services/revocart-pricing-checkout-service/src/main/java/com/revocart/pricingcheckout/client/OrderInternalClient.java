package com.revocart.pricingcheckout.client;

import com.revocart.pricingcheckout.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

@Component
public class OrderInternalClient {

    private final RestClient client;

    public OrderInternalClient(
            @Value("${revocart.services.order-url:http://localhost:8086}") String baseUrl,
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    public Map<String, Object> createOrder(Map<String, Object> request) {
        return createOrder(request, null);
    }

    public Map<String, Object> createOrder(Map<String, Object> request, String idempotencyKey) {
        try {
            RestClient.RequestHeadersSpec<?> spec = client.post()
                    .uri("/internal/v1/orders")
                    .body(request);
            if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                spec = spec.header("Idempotency-Key", idempotencyKey.trim());
            }
            Map<String, Object> body = spec.retrieve()
                    .body(new ParameterizedTypeReference<>() {});
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (body == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "ORDER_SERVICE_ERROR", "Order could not be created.");
            }
            return body;
        } catch (RestClientResponseException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ORDER_SERVICE_ERROR",
                    "Order service rejected the checkout request.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ORDER_SERVICE_UNAVAILABLE",
                    "Order service is currently unavailable.");
        }
    }
}
