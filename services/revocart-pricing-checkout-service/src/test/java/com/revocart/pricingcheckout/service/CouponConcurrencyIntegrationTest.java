package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.client.CatalogInternalClient;
import com.revocart.pricingcheckout.client.InventoryInternalClient;
import com.revocart.pricingcheckout.client.OrderInternalClient;
import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.request.CouponRequest;
import com.revocart.pricingcheckout.dto.request.GstRegistrationRequest;
import com.revocart.pricingcheckout.dto.request.ShippingAddress;
import com.revocart.pricingcheckout.dto.request.TaxConfigurationRequest;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class CouponConcurrencyIntegrationTest {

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
    private static final ShippingAddress ADDRESS = new ShippingAddress("Buyer", "9876543210",
            "1 MG Road", null, "Bengaluru", "Karnataka", "560001");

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
        pricingService.saveTaxConfiguration(ADMIN, new TaxConfigurationRequest(null, PRODUCT, "8517", new BigDecimal("18")));

        Map<String, Object> product = new java.util.HashMap<>();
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
        when(orderClient.createOrder(any(), any())).thenAnswer(invocation ->
                Map.of("id", UUID.randomUUID().toString(), "orderNumber", "RC-ORD-TEST", "status", "PENDING_PAYMENT"));
    }

    @Test
    void perUserLimitIsNotExceededByConcurrentRequests() throws Exception {
        Instant now = Instant.now();
        pricingService.createCoupon(ADMIN, new CouponRequest("SAVE10", null, "PERCENT", new BigDecimal("10"),
                BigDecimal.ZERO, null, null, null,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), null, 1));

        UUID user = UUID.randomUUID();
        cartCheckoutService.addItem(user, PRODUCT, 1);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            final String key = "concurrent-key-" + i;
            tasks.add(() -> {
                cartCheckoutService.placeOrder(user, new CheckoutRequest(ADDRESS, "SAVE10", "DELIVERY", null, "COD"), key);
                return null;
            });
        }
        List<Future<Object>> futures = executor.invokeAll(tasks);
        int successes = 0;
        int userLimitFailures = 0;
        for (Future<Object> future : futures) {
            try {
                future.get();
                successes++;
            } catch (Exception ex) {
                Throwable cause = ex.getCause();
                if (cause instanceof ApiException apiException
                        && "COUPON_USER_LIMIT_REACHED".equals(apiException.getCode())) {
                    userLimitFailures++;
                } else {
                    throw ex;
                }
            }
        }
        executor.shutdown();
        assertThat(successes).isEqualTo(1);
        assertThat(userLimitFailures).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coupon_redemptions", Integer.class)).isEqualTo(1);
    }

    @Test
    void globalUsageLimitIsNotExceededByConcurrentRequests() throws Exception {
        Instant now = Instant.now();
        pricingService.createCoupon(ADMIN, new CouponRequest("GLOBAL1", null, "PERCENT", new BigDecimal("10"),
                BigDecimal.ZERO, null, null, null,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), 1, 2));

        UUID user1 = UUID.randomUUID();
        UUID user2 = UUID.randomUUID();
        cartCheckoutService.addItem(user1, PRODUCT, 1);
        cartCheckoutService.addItem(user2, PRODUCT, 1);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Callable<Object>> tasks = new ArrayList<>();
        tasks.add(() -> {
            cartCheckoutService.placeOrder(user1, new CheckoutRequest(ADDRESS, "GLOBAL1", "DELIVERY", null, "COD"),
                    "global-key-1");
            return null;
        });
        tasks.add(() -> {
            cartCheckoutService.placeOrder(user2, new CheckoutRequest(ADDRESS, "GLOBAL1", "DELIVERY", null, "COD"),
                    "global-key-2");
            return null;
        });
        List<Future<Object>> futures = executor.invokeAll(tasks);
        int successes = 0;
        int globalLimitFailures = 0;
        for (Future<Object> future : futures) {
            try {
                future.get();
                successes++;
            } catch (Exception ex) {
                Throwable cause = ex.getCause();
                if (cause instanceof ApiException apiException
                        && "COUPON_USAGE_LIMIT_REACHED".equals(apiException.getCode())) {
                    globalLimitFailures++;
                } else {
                    throw ex;
                }
            }
        }
        executor.shutdown();
        assertThat(successes).isEqualTo(1);
        assertThat(globalLimitFailures).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coupon_redemptions", Integer.class)).isEqualTo(1);
    }

    @Test
    void duplicateConfirmIsIdempotent() throws Exception {
        Instant now = Instant.now();
        var coupon = pricingService.createCoupon(ADMIN, new CouponRequest("CONFIRM1", null, "PERCENT", new BigDecimal("10"),
                BigDecimal.ZERO, null, null, null,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), null, 2));
        UUID user = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        pricingService.reserveCoupon(coupon.id(), user, "confirm-ref", new BigDecimal("10.00"));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            tasks.add(() -> {
                pricingService.confirmCoupon("confirm-ref", orderId);
                return null;
            });
        }
        executor.invokeAll(tasks);
        executor.shutdown();

        String status = jdbc.queryForObject(
                "SELECT status FROM coupon_redemptions WHERE checkout_reference = 'confirm-ref'", String.class);
        assertThat(status).isEqualTo("CONFIRMED");
    }

    @Test
    void duplicateCancelIsIdempotent() throws Exception {
        Instant now = Instant.now();
        var coupon = pricingService.createCoupon(ADMIN, new CouponRequest("CANCEL1", null, "PERCENT", new BigDecimal("10"),
                BigDecimal.ZERO, null, null, null,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), null, 2));
        UUID user = UUID.randomUUID();
        pricingService.reserveCoupon(coupon.id(), user, "cancel-ref", new BigDecimal("10.00"));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            tasks.add(() -> {
                pricingService.cancelCoupon("cancel-ref");
                return null;
            });
        }
        executor.invokeAll(tasks);
        executor.shutdown();

        String status = jdbc.queryForObject(
                "SELECT status FROM coupon_redemptions WHERE checkout_reference = 'cancel-ref'", String.class);
        assertThat(status).isEqualTo("CANCELLED");
    }

    @Test
    void cancelledRedemptionDoesNotConsumeUsageLimit() {
        Instant now = Instant.now();
        var coupon = pricingService.createCoupon(ADMIN, new CouponRequest("LIMIT1", null, "PERCENT", new BigDecimal("10"),
                BigDecimal.ZERO, null, null, null,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), 1, 2));
        UUID user1 = UUID.randomUUID();
        UUID user2 = UUID.randomUUID();
        pricingService.reserveCoupon(coupon.id(), user1, "limit-ref-1", new BigDecimal("10.00"));
        pricingService.cancelCoupon("limit-ref-1");

        var second = pricingService.reserveCoupon(coupon.id(), user2, "limit-ref-2", new BigDecimal("10.00"));
        assertThat(second).isNotNull();
        Integer activeCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM coupon_redemptions WHERE status IN ('RESERVED', 'CONFIRMED')", Integer.class);
        assertThat(activeCount).isEqualTo(1);
    }

    @Test
    void reserveCouponReplaysExistingRedemption() {
        Instant now = Instant.now();
        var coupon = pricingService.createCoupon(ADMIN, new CouponRequest("REPLAY1", null, "PERCENT", new BigDecimal("10"),
                BigDecimal.ZERO, null, null, null,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), null, 2));
        UUID user = UUID.randomUUID();
        var first = pricingService.reserveCoupon(coupon.id(), user, "replay-ref", new BigDecimal("10.00"));
        var second = pricingService.reserveCoupon(coupon.id(), user, "replay-ref", new BigDecimal("10.00"));

        assertThat(first).isNotNull();
        assertThat(second).isNotNull();
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coupon_redemptions WHERE checkout_reference = 'replay-ref'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void cancelledRedemptionFreesPerUserLimit() {
        Instant now = Instant.now();
        var coupon = pricingService.createCoupon(ADMIN, new CouponRequest("PERUSER1", null, "PERCENT", new BigDecimal("10"),
                BigDecimal.ZERO, null, null, null,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), null, 1));
        UUID user = UUID.randomUUID();
        pricingService.reserveCoupon(coupon.id(), user, "peruser-ref-1", new BigDecimal("10.00"));
        pricingService.cancelCoupon("peruser-ref-1");

        var second = pricingService.reserveCoupon(coupon.id(), user, "peruser-ref-2", new BigDecimal("10.00"));
        assertThat(second).isNotNull();
    }
}
