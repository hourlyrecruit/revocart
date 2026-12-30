package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.dto.request.CouponRequest;
import com.revocart.pricingcheckout.dto.request.PromotionRequest;
import com.revocart.pricingcheckout.dto.response.CouponResponse;
import com.revocart.pricingcheckout.dto.response.PromotionResponse;
import com.revocart.pricingcheckout.dto.request.GstRegistrationRequest;
import com.revocart.pricingcheckout.dto.request.TaxConfigurationRequest;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class PromotionCouponRegressionIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @MockitoBean
    com.revocart.pricingcheckout.client.CatalogInternalClient catalogClient;
    @MockitoBean
    com.revocart.pricingcheckout.client.InventoryInternalClient inventoryClient;
    @MockitoBean
    com.revocart.pricingcheckout.client.OrderInternalClient orderClient;

    @Autowired
    PricingService pricingService;
    @Autowired
    JdbcTemplate jdbc;

    private static final UUID ADMIN = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID PRODUCT = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM coupon_redemptions");
        jdbc.update("DELETE FROM coupons");
        jdbc.update("DELETE FROM promotion_rules");
    }

    @Test
    void createCouponAcceptsSwaggerSampleZeroValues() {
        Instant now = Instant.now();
        CouponResponse coupon = pricingService.createCoupon(ADMIN, new CouponRequest(
                "QADEC2026", null, "PERCENT", new BigDecimal("10"),
                BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(),
                0, 0));

        assertThat(coupon.code()).isEqualTo("QADEC2026");
        assertThat(coupon.usageLimit()).isNull();
        assertThat(coupon.perUserLimit()).isEqualTo(1);
        assertThat(coupon.maxDiscountAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void equalPriorityPromotionsApplyBestDeterministicDiscount() {
        Instant now = Instant.now();
        pricingService.saveGstRegistration(ADMIN, new GstRegistrationRequest("RevoCart Demo Pvt Ltd",
                "Bengaluru, Karnataka", "29ABCDE1234F1Z5", "Karnataka", "29", "RC-INV"));
        pricingService.saveTaxConfiguration(ADMIN, new TaxConfigurationRequest(null, PRODUCT, "8517", new BigDecimal("18")));
        pricingService.createPromotion(ADMIN, new PromotionRequest(
                "Lower Discount", null, null, "PERCENT", new BigDecimal("10"),
                1, null, now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), 5));
        pricingService.createPromotion(ADMIN, new PromotionRequest(
                "Higher Discount", null, null, "PERCENT", new BigDecimal("20"),
                1, null, now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(), 5));

        PricingService.PricingResult result = pricingService.price(
                List.of(new PricingService.LineInput(PRODUCT, null, "SKU", "Product", null, "NEW",
                        new BigDecimal("1000.00"), 1)),
                null, UUID.randomUUID(), "DELIVERY", "Karnataka", "Bengaluru", "560001");

        assertThat(result.lines().get(0).promotionDiscount()).isEqualByComparingTo("200.00");
    }

    @Test
    void createPromotionAcceptsSwaggerSampleZeroValuesAndGlobalTarget() {
        Instant now = Instant.now();
        PromotionResponse promotion = pricingService.createPromotion(ADMIN, new PromotionRequest(
                "Promo Sample", null, null, "PERCENT", new BigDecimal("10"),
                0, BigDecimal.ZERO,
                now.minusSeconds(3600).toString(), now.plusSeconds(3600).toString(),
                0));

        assertThat(promotion.name()).isEqualTo("Promo Sample");
        assertThat(promotion.minQuantity()).isEqualTo(1);
        assertThat(promotion.applicableProductId()).isNull();
        assertThat(promotion.applicableCategoryId()).isNull();
    }
}
