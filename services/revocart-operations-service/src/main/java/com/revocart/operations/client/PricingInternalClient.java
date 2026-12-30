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

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class PricingInternalClient {

    private final RestClient client;

    public PricingInternalClient(
            @Value("${revocart.services.pricing-url:http://localhost:8085}") String baseUrl,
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

    public List<Map<String, Object>> listOffers() {
        try {
            List<Map<String, Object>> body = client.get()
                    .uri("/internal/v1/promotions/offers")
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return body == null ? List.of() : body;
        } catch (RestClientResponseException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PRICING_SERVICE_ERROR",
                    "Unable to load offers.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PRICING_SERVICE_UNAVAILABLE",
                    "Pricing service is currently unavailable.");
        }
    }

    public Map<String, Object> setOfferActive(UUID id, boolean active) {
        try {
            Map<String, Object> body = client.post()
                    .uri("/internal/v1/promotions/offers/{id}/active", id)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("active", active))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return body == null ? Map.of() : body;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(HttpStatus.NOT_FOUND, "OFFER_NOT_FOUND", "Offer was not found.");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PRICING_SERVICE_ERROR",
                    "Unable to update the offer.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PRICING_SERVICE_UNAVAILABLE",
                    "Pricing service is currently unavailable.");
        }
    }
}