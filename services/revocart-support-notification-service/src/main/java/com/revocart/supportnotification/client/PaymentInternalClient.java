package com.revocart.supportnotification.client;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.supportnotification.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class PaymentInternalClient {

    private final RestClient client;

    public PaymentInternalClient(
            @Value("${revocart.services.payment-url:http://localhost:8087}") String baseUrl,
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

    public Map<String, Object> createRefund(UUID paymentId, UUID orderId, BigDecimal amount, String reason,
                                            String idempotencyKey, UUID actorId) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (paymentId != null) {
            body.put("paymentId", paymentId.toString());
        }
        if (orderId != null) {
            body.put("orderId", orderId.toString());
        }
        body.put("amount", amount);
        body.put("reason", reason);
        body.put("idempotencyKey", idempotencyKey);
        if (actorId != null) {
            body.put("actorId", actorId.toString());
        }
        try {
            Map<String, Object> response = client.post()
                    .uri("/internal/v1/payments/refunds")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            if (response == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "REFUND_SERVICE_ERROR",
                        "Payment service did not return refund details.");
            }
            return response;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND",
                        "No refundable payment was found for the order.");
            }
            if (ex.getStatusCode().value() == 409) {
                throw new ApiException(HttpStatus.CONFLICT, "REFUND_CONFLICT",
                        "Refund could not be created due to a payment state conflict.");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REFUND_SERVICE_ERROR",
                    "Payment service could not initiate the refund.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_SERVICE_UNAVAILABLE",
                    "Payment service is currently unavailable.");
        }
    }
}
