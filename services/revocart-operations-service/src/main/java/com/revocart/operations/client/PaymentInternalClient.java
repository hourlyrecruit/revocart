package com.revocart.operations.client;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.operations.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

@Component
public class PaymentInternalClient {

    private final RestClient client;

    public PaymentInternalClient(
            @Value("${revocart.services.payment-url:http://localhost:8087}") String baseUrl,
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.client = RevocartRestClients.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    public Map<String, Object> recordSellingPayment(Map<String, Object> payload) {
        try {
            return client.post()
                    .uri("/internal/v1/selling-payments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 400) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_REJECTED",
                        "Selling payment details were rejected. Check the amount and payout method.");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_SERVICE_ERROR",
                    "Unable to record the selling payment.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_SERVICE_UNAVAILABLE",
                    "Payment service is currently unavailable.");
        }
    }
}
