package com.revocart.orderfulfillment.client;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.orderfulfillment.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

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

    public Map<String, Object> getGstConfiguration() {
        try {
            Map<String, Object> body = client.get()
                    .uri("/internal/v1/pricing/gst-configuration")
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            if (body == null) {
                throw new ApiException(HttpStatus.CONFLICT, "GST_CONFIGURATION_NOT_FOUND",
                        "GST registration details are not configured.");
            }
            return body;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(HttpStatus.CONFLICT, "GST_CONFIGURATION_NOT_FOUND",
                        "GST registration details are not configured.");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PRICING_SERVICE_ERROR",
                    "Unable to load GST configuration.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PRICING_SERVICE_UNAVAILABLE",
                    "Pricing service is currently unavailable.");
        }
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> listTaxConfigurations() {
        try {
            List<Map<String, Object>> body = client.get()
                    .uri("/internal/v1/pricing/tax-configurations")
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return body == null ? List.of() : body;
        } catch (RestClientResponseException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PRICING_SERVICE_ERROR",
                    "Unable to load tax configurations.");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PRICING_SERVICE_UNAVAILABLE",
                    "Pricing service is currently unavailable.");
        }
    }
}
