package com.revocart.pricingcheckout.mapper;

import com.revocart.pricingcheckout.dto.response.CouponRedemptionResponse;
import com.revocart.pricingcheckout.dto.response.CouponResponse;
import com.revocart.pricingcheckout.dto.response.GstRegistrationResponse;
import com.revocart.pricingcheckout.dto.response.PromotionResponse;
import com.revocart.pricingcheckout.dto.response.ShippingRateResponse;
import com.revocart.pricingcheckout.dto.response.ShippingZoneResponse;
import com.revocart.pricingcheckout.dto.response.TaxConfigurationResponse;
import com.revocart.pricingcheckout.service.PricingService;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

public final class PricingMapper {

    private PricingMapper() {
    }

    public static TaxConfigurationResponse mapTax(ResultSet rs) throws SQLException {
        return new TaxConfigurationResponse(rs.getObject("id", UUID.class),
                rs.getObject("category_id", UUID.class), rs.getObject("product_id", UUID.class),
                rs.getString("hsn_sac"), rs.getBigDecimal("gst_rate"), rs.getBoolean("active"),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")));
    }

    public static GstRegistrationResponse mapGstRegistration(ResultSet rs) throws SQLException {
        return new GstRegistrationResponse(rs.getObject("id", UUID.class),
                rs.getString("legal_business_name"), rs.getString("business_address"),
                rs.getString("gstin"), rs.getString("state"), rs.getString("state_code"),
                rs.getString("invoice_series_prefix"), toInstant(rs.getTimestamp("updated_at")));
    }

    public static PricingService.TaxRate mapTaxRate(ResultSet rs) throws SQLException {
        return new PricingService.TaxRate(rs.getString("hsn_sac"), rs.getBigDecimal("gst_rate"));
    }

    public static PricingService.CouponRow mapCouponRow(ResultSet rs) throws SQLException {
        return new PricingService.CouponRow(rs.getObject("id", UUID.class), rs.getString("code"),
                rs.getString("description"), rs.getString("discount_type"), rs.getBigDecimal("discount_value"),
                rs.getBigDecimal("min_order_amount"), rs.getBigDecimal("max_discount_amount"),
                rs.getObject("applicable_product_id", UUID.class), rs.getObject("applicable_category_id", UUID.class),
                toInstant(rs.getTimestamp("starts_at")), toInstant(rs.getTimestamp("ends_at")),
                rs.getObject("usage_limit", Integer.class), rs.getInt("per_user_limit"), rs.getBoolean("active"),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")));
    }

    public static CouponResponse mapCoupon(ResultSet rs) throws SQLException {
        PricingService.CouponRow row = mapCouponRow(rs);
        return new CouponResponse(row.id(), row.code(), row.description(), row.discountType(), row.discountValue(),
                row.minOrderAmount(), row.maxDiscountAmount(), row.applicableProductId(),
                row.applicableCategoryId(), row.startsAt(), row.endsAt(), row.usageLimit(),
                row.perUserLimit(), row.active(), row.createdAt(), row.updatedAt());
    }

    public static PricingService.PromotionRow mapPromotionRow(ResultSet rs) throws SQLException {
        return new PricingService.PromotionRow(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getObject("applicable_product_id", UUID.class), rs.getObject("applicable_category_id", UUID.class),
                rs.getString("discount_type"), rs.getBigDecimal("discount_value"), rs.getInt("min_quantity"),
                rs.getBigDecimal("max_discount_amount"), toInstant(rs.getTimestamp("starts_at")),
                toInstant(rs.getTimestamp("ends_at")), rs.getInt("priority"), rs.getBoolean("active"),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")));
    }

    public static PromotionResponse mapPromotion(ResultSet rs) throws SQLException {
        PricingService.PromotionRow row = mapPromotionRow(rs);
        return new PromotionResponse(row.id(), row.name(), row.productId(), row.categoryId(),
                row.discountType(), row.discountValue(), row.minQuantity(), row.maxDiscountAmount(),
                row.startsAt(), row.endsAt(), row.priority(), row.active(), row.createdAt(), row.updatedAt());
    }

    public static PricingService.ZoneRow mapZoneRow(ResultSet rs) throws SQLException {
        return new PricingService.ZoneRow(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("country"),
                rs.getString("state"), rs.getString("city"), rs.getString("pincode_prefix"),
                rs.getBoolean("active"));
    }

    public static ShippingZoneResponse mapZone(ResultSet rs) throws SQLException {
        PricingService.ZoneRow row = mapZoneRow(rs);
        return new ShippingZoneResponse(row.id(), row.name(), row.country(), row.state(), row.city(),
                row.pincodePrefix(), row.active());
    }

    public static PricingService.RateRow mapRateRow(ResultSet rs) throws SQLException {
        return new PricingService.RateRow(rs.getObject("id", UUID.class), rs.getObject("zone_id", UUID.class),
                rs.getString("rate_type"), rs.getString("courier_provider"), rs.getBigDecimal("base_rate"),
                rs.getBigDecimal("free_shipping_threshold"), rs.getString("subsidy_type"),
                rs.getBigDecimal("subsidy_value"), rs.getInt("eta_min_days"), rs.getInt("eta_max_days"),
                rs.getBoolean("active"), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    public static ShippingRateResponse mapRate(ResultSet rs) throws SQLException {
        PricingService.RateRow row = mapRateRow(rs);
        return new ShippingRateResponse(row.id(), row.zoneId(), row.rateType(), row.courierProvider(),
                row.baseRate(), row.freeShippingThreshold(), row.subsidyType(), row.subsidyValue(),
                row.etaMinDays(), row.etaMaxDays(), row.active(), row.createdAt(), row.updatedAt());
    }

    public static CouponRedemptionResponse mapCouponRedemption(ResultSet rs, String checkoutReference) throws SQLException {
        return new CouponRedemptionResponse(rs.getObject("id", UUID.class),
                rs.getObject("coupon_id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getString("checkout_reference"), rs.getObject("order_id", UUID.class),
                rs.getBigDecimal("discount_amount"), rs.getString("status"),
                toInstant(rs.getTimestamp("created_at")));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
