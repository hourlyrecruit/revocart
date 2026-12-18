package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.client.CatalogInternalClient;
import com.revocart.pricingcheckout.client.InventoryInternalClient;
import com.revocart.pricingcheckout.client.OrderInternalClient;
import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.request.CouponRequest;
import com.revocart.pricingcheckout.dto.request.GstRegistrationRequest;
import com.revocart.pricingcheckout.dto.request.ShippingAddress;
import com.revocart.pricingcheckout.dto.request.TaxConfigurationRequest;
import com.revocart.pricingcheckout.dto.response.CheckoutPreviewResponse;
import com.revocart.pricingcheckout.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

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
class CheckoutFlowIntegrationTest {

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

    private final AtomicInteger orderCalls = new AtomicInteger();
    private final AtomicInteger reserveCalls = new AtomicInteger();

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM coupon_redemptions");
        jdbc.update("DELETE FROM coupons");
        jdbc.update("DELETE FROM checkout_idempotency");
        jdbc.update("DELETE FROM cart_items");
        jdbc.update("DELETE FROM carts");
        jdbc.update("DELETE FROM tax_configurations");
        jdbc.update("DELETE FROM gst_registration");

        pricingService.saveGstRegistration(ADMIN, new GstRegistrationRequest("RevoCart Demo Pvt Ltd",
                "Bengaluru, Karnataka", "29ABCDE1234F1Z5", "Karnataka", "29", "RC-INV"));
        // Product-level tax with no category. This path used to fail in PostgreSQL with an
        // untyped NULL parameter in the tax lookup query.
        pricingService.saveTaxConfiguration(ADMIN, new TaxConfigurationRequest(null, PRODUCT, "8517", new BigDecimal("18")));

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

        orderCalls.set(0);
        reserveCalls.set(0);
        when(inventoryClient.reserve(any())).thenAnswer(invocation -> {
            reserveCalls.incrementAndGet();
            return Map.of("status", "ACTIVE");
        });
        doNothing().when(inventoryClient).release(anyString(), anyString());
        when(orderClient.createOrder(any(), any())).thenAnswer(invocation -> {
            orderCalls.incrementAndGet();
            return Map.of(
                    "id", UUID.randomUUID().toString(),
                    "orderNumber", "RC-ORD-TEST-" + orderCalls.get(),
                    "status", "PENDING_PAYMENT");
        });
    }

    @Test
    void previewAppliesProductTaxWhenCartItemHasNoCategory() {
        UUID customer = UUID.randomUUID();
        cartCheckoutService.addItem(customer, PRODUCT, 2);

        CheckoutPreviewResponse preview = cartCheckoutService.preview(customer, null, "DELIVERY",
                null, "Karnataka", "Bengaluru", "560001");

        assertThat(preview.subtotal()).isEqualByComparingTo("2000.00");
        assertThat(preview.taxAmount()).isEqualByComparingTo("360.00");
        assertThat(preview.cgstAmount()).isEqualByComparingTo("180.00");
        assertThat(preview.sgstAmount()).isEqualByComparingTo("180.00");
        assertThat(preview.total()).isEqualByComparingTo("2360.00");
    }

    @Test
    void placeOrderWritesIdempotencyRowAndReplaysSameOrder() {
        UUID customer = UUID.randomUUID();
        cartCheckoutService.addItem(customer, PRODUCT, 1);
        CheckoutRequest request = new CheckoutRequest(ADDRESS, null, "DELIVERY", null, "COD");

        // Runs without an outer transaction on purpose: the repository method must open its own.
        Map<String, Object> first = cartCheckoutService.placeOrder(customer, request, "checkout-key-1");

        assertThat(first).containsKeys("id", "orderNumber");
        assertThat(orderCalls).hasValue(1);
        assertThat(reserveCalls).hasValue(1);
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, order_id FROM checkout_idempotency WHERE user_id = ? AND idempotency_key = ?",
                customer, "checkout-key-1");
        assertThat(row.get("status")).isEqualTo("COMPLETED");
        assertThat(row.get("order_id").toString()).isEqualTo(first.get("id").toString());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cart_items", Integer.class)).isZero();

        Map<String, Object> replay = cartCheckoutService.placeOrder(customer, request, "checkout-key-1");

        assertThat(replay.get("id")).isEqualTo(first.get("id"));
        assertThat(orderCalls).hasValue(1);
        assertThat(reserveCalls).hasValue(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM checkout_idempotency", Integer.class)).isEqualTo(1);
    }

    @Test
    void couponIsReservedThenConfirmedAndUsageLimitIsEnforced() {
        UUID customer = UUID.randomUUID();
        UUID otherCustomer = UUID.randomUUID();
        Instant now = Instant.now();
        pricingService.createCoupon(ADMIN, new CouponRequest("SAVE10", "Ten percent off", "PERCENT",
                new BigDecimal("10"), BigDecimal.ZERO, null, null, null,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), 1, 1));
        cartCheckoutService.addItem(customer, PRODUCT, 1);

        CheckoutPreviewResponse preview = cartCheckoutService.preview(customer, "SAVE10", "DELIVERY",
                null, "Karnataka", "Bengaluru", "560001");
        assertThat(preview.couponDiscountAmount()).isEqualByComparingTo("100.00");
        assertThat(preview.taxAmount()).isEqualByComparingTo("162.00");
        assertThat(preview.total()).isEqualByComparingTo("1062.00");

        CheckoutRequest request = new CheckoutRequest(ADDRESS, "SAVE10", "DELIVERY", null, "COD");
        Map<String, Object> order = cartCheckoutService.placeOrder(customer, request, "coupon-key-1");

        Map<String, Object> redemption = jdbc.queryForMap(
                "SELECT status, order_id, discount_amount FROM coupon_redemptions");
        assertThat(redemption.get("status")).isEqualTo("CONFIRMED");
        assertThat(redemption.get("order_id").toString()).isEqualTo(order.get("id").toString());
        assertThat((BigDecimal) redemption.get("discount_amount")).isEqualByComparingTo("100.00");

        cartCheckoutService.placeOrder(customer, request, "coupon-key-1");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coupon_redemptions", Integer.class)).isEqualTo(1);
        assertThat(orderCalls).hasValue(1);

        cartCheckoutService.addItem(otherCustomer, PRODUCT, 1);
        assertThatThrownBy(() -> cartCheckoutService.preview(otherCustomer, "SAVE10", "DELIVERY",
                null, "Karnataka", "Bengaluru", "560001"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("COUPON_USAGE_LIMIT_REACHED");
    }
}
