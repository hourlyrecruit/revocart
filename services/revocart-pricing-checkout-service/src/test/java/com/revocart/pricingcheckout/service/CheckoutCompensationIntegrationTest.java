package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.client.CatalogInternalClient;
import com.revocart.pricingcheckout.client.InventoryInternalClient;
import com.revocart.pricingcheckout.client.OrderInternalClient;
import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.request.ShippingAddress;
import com.revocart.pricingcheckout.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class CheckoutCompensationIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @MockitoBean
    CatalogInternalClient catalogClient;
    @MockitoBean
    InventoryInternalClient inventoryClient;
    @MockitoBean
    OrderInternalClient orderClient;

    @Autowired
    CartCheckoutService cartCheckoutService;
    @Autowired
    PricingService pricingService;
    @Autowired
    JdbcTemplate jdbc;

    private static final UUID ADMIN = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID PRODUCT = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final ShippingAddress ADDRESS = new ShippingAddress("Verify Buyer", "9876543210",
            "12 MG Road", null, "Bengaluru", "Karnataka", "560001");

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM coupon_redemptions");
        jdbc.update("DELETE FROM coupons");
        jdbc.update("DELETE FROM checkout_idempotency");
        jdbc.update("DELETE FROM checkout_saga");
        jdbc.update("DELETE FROM cart_items");
        jdbc.update("DELETE FROM carts");
        jdbc.update("DELETE FROM tax_configurations");
        jdbc.update("DELETE FROM gst_registration");

        pricingService.saveGstRegistration(ADMIN, new com.revocart.pricingcheckout.dto.request.GstRegistrationRequest(
                "RevoCart Demo Pvt Ltd", "Bengaluru, Karnataka", "29ABCDE1234F1Z5", "Karnataka", "29", "RC-INV"));
        pricingService.saveTaxConfiguration(ADMIN, new com.revocart.pricingcheckout.dto.request.TaxConfigurationRequest(
                null, PRODUCT, "8517", new BigDecimal("18")));

        Map<String, Object> product = new HashMap<>();
        product.put("id", PRODUCT.toString());
        product.put("sku", "RC-TEST-001");
        product.put("name", "Test Phone");
        product.put("brand", "RevoCart");
        product.put("categoryId", null);
        product.put("imageUrl", null);
        product.put("productType", "NEW");
        product.put("price", new BigDecimal("1000.00"));
        product.put("currency", "INR");
        product.put("status", "ACTIVE");
        when(catalogClient.getProduct(PRODUCT)).thenReturn(product);
        when(inventoryClient.availability(PRODUCT)).thenReturn(Map.of("availableUnits", 10));

        when(inventoryClient.reserve(any())).thenReturn(Map.of("status", "ACTIVE"));
        doNothing().when(inventoryClient).release(anyString(), anyString());
        when(orderClient.createOrder(any(), any())).thenThrow(new ApiException(HttpStatus.BAD_GATEWAY,
                "ORDER_SERVICE_ERROR", "Unable to create order."));
    }

    @Test
    void orderCreationFailureReleasesReservationAndMarksSagaFailed() {
        UUID customer = UUID.randomUUID();
        cartCheckoutService.addItem(customer, PRODUCT, 1);
        CheckoutRequest request = new CheckoutRequest(ADDRESS, null, "DELIVERY", null, "COD");

        assertThatThrownBy(() -> cartCheckoutService.placeOrder(customer, request, "compensation-key-1"))
                .isInstanceOf(ApiException.class);

        verify(inventoryClient, times(1)).release(anyString(), anyString());
        Map<String, Object> saga = jdbc.queryForMap(
                "SELECT status, current_step, compensation_status FROM checkout_saga WHERE user_id = ?", customer);
        assertThat(saga.get("status")).isEqualTo("FAILED");
        assertThat(saga.get("current_step")).isEqualTo("CREATE_ORDER");
        assertThat(saga.get("compensation_status")).isEqualTo("INVENTORY_RELEASED_AND_COUPON_CANCELLED");
        Map<String, Object> idempotency = jdbc.queryForMap(
                "SELECT status FROM checkout_idempotency WHERE user_id = ? AND idempotency_key = ?",
                customer, "compensation-key-1");
        assertThat(idempotency.get("status")).isEqualTo("FAILED");
    }
}