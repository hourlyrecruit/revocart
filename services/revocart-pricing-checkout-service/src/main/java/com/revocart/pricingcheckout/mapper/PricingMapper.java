package com.revocart.pricingcheckout.mapper;

import com.revocart.pricingcheckout.dto.response.CouponRedemptionResponse;
import com.revocart.pricingcheckout.dto.response.CouponResponse;
import com.revocart.pricingcheckout.dto.response.GstRegistrationResponse;
import com.revocart.pricingcheckout.dto.response.PromotionResponse;
import com.revocart.pricingcheckout.dto.response.ShippingRateResponse;
import com.revocart.pricingcheckout.dto.response.ShippingZoneResponse;
import com.revocart.pricingcheckout.dto.response.TaxConfigurationResponse;
import com.revocart.pricingcheckout.service.PricingService;

import jakarta.persistence.Tuple;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class PricingMapper {

    private PricingMapper() {
    }

    public static TaxConfigurationResponse mapTax(Tuple t) {
        return new TaxConfigurationResponse(t.get("id", UUID.class),
                t.get("category_id", UUID.class), t.get("product_id", UUID.class),
                t.get("hsn_sac", String.class), t.get("gst_rate", BigDecimal.class), Boolean.TRUE.equals(t.get("active", Boolean.class)),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    public static GstRegistrationResponse mapGstRegistration(Tuple t) {
        return new GstRegistrationResponse(t.get("id", UUID.class),
                t.get("legal_business_name", String.class), t.get("business_address", String.class),
                t.get("gstin", String.class), t.get("state", String.class), t.get("state_code", String.class),
                t.get("invoice_series_prefix", String.class), toInstant(t.get("updated_at")));
    }

    public static PricingService.TaxRate mapTaxRate(Tuple t) {
        return new PricingService.TaxRate(t.get("hsn_sac", String.class), t.get("gst_rate", BigDecimal.class));
    }

    public static PricingService.CouponRow mapCouponRow(Tuple t) {
        return new PricingService.CouponRow(t.get("id", UUID.class), t.get("code", String.class),
                t.get("description", String.class), t.get("discount_type", String.class), t.get("discount_value", BigDecimal.class),
                t.get("min_order_amount", BigDecimal.class), t.get("max_discount_amount", BigDecimal.class),
                t.get("applicable_product_id", UUID.class), t.get("applicable_category_id", UUID.class),
                toInstant(t.get("starts_at")), toInstant(t.get("ends_at")),
                t.get("usage_limit", Integer.class), ((Number) t.get("per_user_limit")).intValue(), Boolean.TRUE.equals(t.get("active", Boolean.class)),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    public static CouponResponse mapCoupon(Tuple t) {
        PricingService.CouponRow row = mapCouponRow(t);
        return new CouponResponse(row.id(), row.code(), row.description(), row.discountType(), row.discountValue(),
                row.minOrderAmount(), row.maxDiscountAmount(), row.applicableProductId(),
                row.applicableCategoryId(), row.startsAt(), row.endsAt(), row.usageLimit(),
                row.perUserLimit(), row.active(), row.createdAt(), row.updatedAt());
    }

    public static PricingService.PromotionRow mapPromotionRow(Tuple t) {
        return new PricingService.PromotionRow(t.get("id", UUID.class), t.get("name", String.class),
                t.get("applicable_product_id", UUID.class), t.get("applicable_category_id", UUID.class),
                t.get("discount_type", String.class), t.get("discount_value", BigDecimal.class), ((Number) t.get("min_quantity")).intValue(),
                t.get("max_discount_amount", BigDecimal.class), toInstant(t.get("starts_at")),
                toInstant(t.get("ends_at")), ((Number) t.get("priority")).intValue(), Boolean.TRUE.equals(t.get("active", Boolean.class)),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    public static PromotionResponse mapPromotion(Tuple t) {
        PricingService.PromotionRow row = mapPromotionRow(t);
        return new PromotionResponse(row.id(), row.name(), row.productId(), row.categoryId(),
                row.discountType(), row.discountValue(), row.minQuantity(), row.maxDiscountAmount(),
                row.startsAt(), row.endsAt(), row.priority(), row.active(), row.createdAt(), row.updatedAt());
    }

    public static PricingService.ZoneRow mapZoneRow(Tuple t) {
        return new PricingService.ZoneRow(t.get("id", UUID.class), t.get("name", String.class), t.get("country", String.class),
                t.get("state", String.class), t.get("city", String.class), t.get("pincode_prefix", String.class),
                Boolean.TRUE.equals(t.get("active", Boolean.class)));
    }

    public static ShippingZoneResponse mapZone(Tuple t) {
        PricingService.ZoneRow row = mapZoneRow(t);
        return new ShippingZoneResponse(row.id(), row.name(), row.country(), row.state(), row.city(),
                row.pincodePrefix(), row.active());
    }

    public static PricingService.RateRow mapRateRow(Tuple t) {
        return new PricingService.RateRow(t.get("id", UUID.class), t.get("zone_id", UUID.class),
                t.get("rate_type", String.class), t.get("courier_provider", String.class), t.get("base_rate", BigDecimal.class),
                t.get("free_shipping_threshold", BigDecimal.class), t.get("subsidy_type", String.class),
                t.get("subsidy_value", BigDecimal.class), ((Number) t.get("eta_min_days")).intValue(), ((Number) t.get("eta_max_days")).intValue(),
                Boolean.TRUE.equals(t.get("active", Boolean.class)), toInstant(t.get("created_at")),
                toInstant(t.get("updated_at")));
    }

    public static ShippingRateResponse mapRate(Tuple t) {
        PricingService.RateRow row = mapRateRow(t);
        return new ShippingRateResponse(row.id(), row.zoneId(), row.rateType(), row.courierProvider(),
                row.baseRate(), row.freeShippingThreshold(), row.subsidyType(), row.subsidyValue(),
                row.etaMinDays(), row.etaMaxDays(), row.active(), row.createdAt(), row.updatedAt());
    }

    public static CouponRedemptionResponse mapCouponRedemption(Tuple t, String checkoutReference) {
        return new CouponRedemptionResponse(t.get("id", UUID.class),
                t.get("coupon_id", UUID.class), t.get("user_id", UUID.class),
                t.get("checkout_reference", String.class), t.get("order_id", UUID.class),
                t.get("discount_amount", BigDecimal.class), t.get("status", String.class),
                toInstant(t.get("created_at")));
    }

    private static Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof OffsetDateTime odt) return odt.toInstant();
        if (value instanceof java.time.ZonedDateTime zdt) return zdt.toInstant();
        if (value instanceof java.time.LocalDateTime ldt) return ldt.atZone(java.time.ZoneOffset.UTC).toInstant();
        return null;
    }
}