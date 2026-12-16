package com.revocart.reporting.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reporting aggregation over the internal statistics endpoints exposed by the domain services.
 * No business data is owned or duplicated here; each section reports the live owning-service view.
 */
@Service
public class ReportingService {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() {
    };

    private final RestClient identityClient;
    private final RestClient catalogClient;
    private final RestClient inventoryClient;
    private final RestClient orderClient;
    private final RestClient paymentClient;
    private final RestClient operationsClient;
    private final RestClient supportClient;

    public ReportingService(
            RestClient.Builder builder,
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken,
            @Value("${revocart.services.identity-url:http://localhost:8081}") String identityUrl,
            @Value("${revocart.services.catalog-url:http://localhost:8083}") String catalogUrl,
            @Value("${revocart.services.inventory-url:http://localhost:8084}") String inventoryUrl,
            @Value("${revocart.services.order-url:http://localhost:8086}") String orderUrl,
            @Value("${revocart.services.payment-url:http://localhost:8087}") String paymentUrl,
            @Value("${revocart.services.operations-url:http://localhost:8088}") String operationsUrl,
            @Value("${revocart.services.support-url:http://localhost:8089}") String supportUrl) {
        this.identityClient = client(builder, identityUrl, internalToken);
        this.catalogClient = client(builder, catalogUrl, internalToken);
        this.inventoryClient = client(builder, inventoryUrl, internalToken);
        this.orderClient = client(builder, orderUrl, internalToken);
        this.paymentClient = client(builder, paymentUrl, internalToken);
        this.operationsClient = client(builder, operationsUrl, internalToken);
        this.supportClient = client(builder, supportUrl, internalToken);
    }

    public Overview overview() {
        Map<String, Section> sections = new LinkedHashMap<>();
        sections.put("customers", customers());
        sections.put("catalog", catalog());
        sections.put("inventory", inventory());
        sections.put("orders", orders());
        sections.put("payments", payments());
        sections.put("acquisitions", acquisitions());
        sections.put("support", support());
        sections.put("notifications", notifications());
        boolean degraded = sections.values().stream().anyMatch(section -> !section.available());
        return new Overview(Instant.now(), degraded, sections);
    }

    public Section customers() {
        return fetch("identity-service", "customers", identityClient, "/internal/v1/identity/stats");
    }

    public Section catalog() {
        return fetch("catalog-search-service", "catalog", catalogClient, "/internal/v1/catalog/stats");
    }

    public Section inventory() {
        return fetch("inventory-refurb-service", "inventory", inventoryClient, "/internal/v1/inventory/stats");
    }

    public Section orders() {
        return fetch("order-fulfillment-service", "orders", orderClient, "/internal/v1/orders/stats");
    }

    public Section payments() {
        return fetch("payment-service", "payments", paymentClient, "/internal/v1/payments/stats");
    }

    public Section acquisitions() {
        return fetch("operations-service", "acquisitions", operationsClient, "/internal/v1/selling-requests/stats");
    }

    public Section support() {
        return fetch("support-notification-service", "support", supportClient, "/internal/v1/support/stats");
    }

    public Section notifications() {
        return fetch("support-notification-service", "notifications", supportClient, "/internal/v1/notifications/stats");
    }

    private RestClient client(RestClient.Builder builder, String baseUrl, String internalToken) {
        return builder.clone()
                .baseUrl(baseUrl)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    private Section fetch(String service, String section, RestClient client, String path) {
        try {
            Map<String, Object> data = client.get()
                    .uri(path)
                    .retrieve()
                    .body(MAP_TYPE);
            return new Section(service, section, true, data == null ? Map.of() : data, null, null);
        } catch (RestClientResponseException ex) {
            HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
            String error = "Owning service returned " + ex.getStatusCode().value()
                    + (status == null ? "" : " " + status.getReasonPhrase()) + ".";
            return new Section(service, section, false, Map.of(), ex.getStatusCode().value(), error);
        } catch (ResourceAccessException ex) {
            return new Section(service, section, false, Map.of(), null,
                    "Owning service is currently unavailable.");
        } catch (RestClientException ex) {
            return new Section(service, section, false, Map.of(), null,
                    "Unable to read reporting data from the owning service.");
        }
    }

    public record Section(String service, String section, boolean available,
                          Map<String, Object> data, Integer httpStatus, String error) {
    }

    public record Overview(Instant generatedAt, boolean degraded, Map<String, Section> sections) {
    }
}
