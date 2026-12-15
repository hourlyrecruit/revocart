package com.revocart.pricingcheckout.client;

import com.revocart.pricingcheckout.config.IntegrationProperties;
import com.revocart.pricingcheckout.dto.response.CheckoutSummary;
import com.revocart.pricingcheckout.exception.ServiceException;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class PeerServiceClient {
    private final RestClient restClient;
    private final IntegrationProperties properties;

    public PeerServiceClient(RestClient peerRestClient, IntegrationProperties properties) {
        this.restClient = peerRestClient;
        this.properties = properties;
    }

    public ProductSnapshot getPublishedProduct(UUID productId) {
        String base = require(properties.catalogBaseUrl(), "M03 catalog");
        ProductSnapshot product = exchange(() -> restClient.get().uri(base + "/api/v1/products/{id}", productId)
                .retrieve().onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new ServiceException(response.getStatusCode().value() == 404
                            ? org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY
                            : org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                            "PRODUCT_NOT_SELLABLE", "Product is not currently sellable.");
                }).body(ProductSnapshot.class));
        if (product == null || !"PUBLISHED".equalsIgnoreCase(product.publicationStatus())
                || !List.of("NEW", "REFURBISHED").contains(product.productType())) {
            throw ServiceException.invalid("Product is not currently sellable.");
        }
        return product;
    }

    public Reservation reserve(UUID checkoutId, List<Map<String, Object>> lines, String key) {
        String base = require(properties.inventoryBaseUrl(), "M04 inventory");
        return exchange(() -> restClient.post().uri(base + "/api/v1/internal/inventory/reservations")
                .header("Idempotency-Key", key)
                .body(Map.of("checkoutId", checkoutId, "ttlSeconds", properties.reservationTtlSeconds(), "items", lines))
                .retrieve().body(Reservation.class));
    }

    public void releaseReservation(UUID reservationId, String key) {
        String base = require(properties.inventoryBaseUrl(), "M04 inventory");
        exchange(() -> restClient.post().uri(base + "/api/v1/internal/inventory/reservations/{id}/release", reservationId)
                .header("Idempotency-Key", key).retrieve().toBodilessEntity());
    }

    public void cancelPendingOrder(UUID orderId, String key) {
        String base = require(properties.ordersBaseUrl(), "M06 orders");
        exchange(() -> restClient.post().uri(base + "/api/v1/orders/{id}/cancel", orderId)
                .header("Idempotency-Key", key).body(Map.of("reason", "PAYMENT_INTENT_CREATION_FAILED"))
                .retrieve().toBodilessEntity());
    }

    public OrderCreated createOrder(UUID checkoutId, UUID buyerId, UUID reservationId,
                                    CheckoutSummary summary, String couponCode,
                                    List<Map<String, Object>> lines, Map<String, String> address, String key) {
        String base = require(properties.ordersBaseUrl(), "M06 orders");
        return exchange(() -> restClient.post().uri(base + "/api/v1/internal/orders")
                .header("Idempotency-Key", key)
                .body(Map.ofEntries(
                        Map.entry("checkoutId", checkoutId), Map.entry("buyerId", buyerId),
                        Map.entry("inventoryReservationId", reservationId), Map.entry("subtotal", summary.subtotal()),
                        Map.entry("discountTotal", summary.discountTotal()), Map.entry("taxTotal", summary.taxTotal()),
                        Map.entry("shippingFee", summary.shippingFee()), Map.entry("grandTotal", summary.grandTotal()),
                        Map.entry("currency", summary.currency()),
                        Map.entry("items", lines), Map.entry("shippingAddress", address)))
                .retrieve().body(OrderCreated.class));
    }

    public PaymentCreated createPayment(UUID checkoutId, UUID orderId, BigDecimal amount,
                                        String currency, String key) {
        String base = require(properties.paymentsBaseUrl(), "M07 payments");
        return exchange(() -> restClient.post().uri(base + "/api/v1/internal/payments/intents")
                .header("Idempotency-Key", key)
                .body(Map.of("checkoutId", checkoutId, "orderId", orderId,
                        "amount", amount, "currency", currency))
                .retrieve().body(PaymentCreated.class));
    }

    private String require(String url, String dependency) {
        if (url == null || url.isBlank()) throw ServiceException.unavailable(dependency + " integration is not configured.");
        return url.replaceAll("/+$", "");
    }

    private <T> T exchange(java.util.function.Supplier<T> action) {
        try {
            T response = action.get();
            if (response == null) throw ServiceException.unavailable("A downstream service returned an empty response.");
            return response;
        } catch (ServiceException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 409) {
                throw ServiceException.conflict("A downstream service rejected the operation due to a state conflict.");
            }
            if (ex.getStatusCode().is4xxClientError()) {
                throw ServiceException.invalid("A downstream service rejected the request.");
            }
            throw ServiceException.unavailable("A required downstream service is unavailable.");
        } catch (RestClientException ex) {
            throw ServiceException.unavailable("A required downstream service is unavailable.");
        }
    }

    public record Reservation(UUID reservationId, Instant expiresAt) {}
    public record ProductSnapshot(UUID productId, String sku, String title, String productType,
                                  String refurbishmentGrade, String publicationStatus) {}
    public record OrderCreated(UUID id) {}
    public record PaymentCreated(UUID paymentId, String gatewayOrderRef, Instant expiresAt) {}
}
