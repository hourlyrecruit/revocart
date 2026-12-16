package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.dto.request.CouponRequest;
import com.revocart.pricingcheckout.dto.request.GstRegistrationRequest;
import com.revocart.pricingcheckout.dto.request.PromotionRequest;
import com.revocart.pricingcheckout.dto.request.ShippingRateRequest;
import com.revocart.pricingcheckout.dto.request.ShippingZoneRequest;
import com.revocart.pricingcheckout.dto.request.TaxConfigurationRequest;
import com.revocart.pricingcheckout.dto.response.CouponRedemptionResponse;
import com.revocart.pricingcheckout.dto.response.CouponResponse;
import com.revocart.pricingcheckout.dto.response.GstRegistrationResponse;
import com.revocart.pricingcheckout.dto.response.PromotionResponse;
import com.revocart.pricingcheckout.dto.response.ShippingRateResponse;
import com.revocart.pricingcheckout.dto.response.ShippingZoneResponse;
import com.revocart.pricingcheckout.dto.response.TaxConfigurationResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface PricingService {

    TaxConfigurationResponse saveTaxConfiguration(UUID actorId, TaxConfigurationRequest request);

    List<TaxConfigurationResponse> listTaxConfigurations();

    TaxConfigurationResponse getTaxConfiguration(UUID id);

    TaxConfigurationResponse setTaxActive(UUID id, boolean active);

    GstRegistrationResponse saveGstRegistration(UUID actorId, GstRegistrationRequest request);

    GstRegistrationResponse getGstRegistration();

    CouponResponse createCoupon(UUID actorId, CouponRequest request);

    CouponResponse setCouponActive(UUID id, boolean active);

    List<CouponResponse> listCoupons();

    CouponResponse getCoupon(UUID id);

    PromotionResponse createPromotion(UUID actorId, PromotionRequest request);

    PromotionResponse setPromotionActive(UUID id, boolean active);

    List<PromotionResponse> listPromotions();

    PromotionResponse getPromotion(UUID id);

    ShippingZoneResponse createShippingZone(ShippingZoneRequest request);

    List<ShippingZoneResponse> listShippingZones();

    ShippingZoneResponse getShippingZone(UUID id);

    ShippingRateResponse createShippingRate(ShippingRateRequest request);

    List<ShippingRateResponse> listShippingRates(UUID zoneId);

    ShippingRateResponse getShippingRate(UUID id);

    Map<String, Object> quoteShipping(String pincode, String city, String state, BigDecimal subtotal);

    PricingResult price(List<LineInput> lines, String couponCode, UUID userId,
                       String fulfillmentMode, String state, String city, String pincode);

    CouponRedemptionResponse reserveCoupon(UUID couponId, UUID userId, String checkoutReference,
                                          BigDecimal discountAmount);

    void confirmCoupon(String checkoutReference, UUID orderId);

    void cancelCoupon(String checkoutReference);

    // Domain records (preserved)
    record TaxRate(String hsnSac, BigDecimal gstRate) {
    }

    record CouponRow(UUID id, String code, String description, String discountType, BigDecimal discountValue,
                     BigDecimal minOrderAmount, BigDecimal maxDiscountAmount, UUID applicableProductId,
                     UUID applicableCategoryId, java.time.Instant startsAt, java.time.Instant endsAt, Integer usageLimit,
                     int perUserLimit, boolean active, java.time.Instant createdAt, java.time.Instant updatedAt) {
    }

    record PromotionRow(UUID id, String name, UUID productId, UUID categoryId, String discountType,
                        BigDecimal discountValue, int minQuantity, BigDecimal maxDiscountAmount,
                        java.time.Instant startsAt, java.time.Instant endsAt, int priority, boolean active,
                        java.time.Instant createdAt, java.time.Instant updatedAt) {
    }

    record ZoneRow(UUID id, String name, String country, String state, String city,
                   String pincodePrefix, boolean active) {
    }

    record RateRow(UUID id, UUID zoneId, String rateType, String courierProvider, BigDecimal baseRate,
                   BigDecimal freeShippingThreshold, String subsidyType, BigDecimal subsidyValue,
                   int etaMinDays, int etaMaxDays, boolean active, java.time.Instant createdAt, java.time.Instant updatedAt) {
    }

    record LineInput(UUID productId, UUID categoryId, String sku, String name, String imageUrl,
                      String productType, BigDecimal unitPrice, int quantity) {
    }

    record PricedLine(LineInput input, BigDecimal baseAmount, BigDecimal promotionDiscount,
                      BigDecimal couponDiscount, TaxRate taxRate, BigDecimal taxableAmount,
                      BigDecimal cgst, BigDecimal sgst, BigDecimal igst, BigDecimal taxAmount) {
        public PricedLine(LineInput input, BigDecimal baseAmount, BigDecimal promotionDiscount,
                          BigDecimal couponDiscount, TaxRate taxRate, BigDecimal taxableAmount) {
            this(input, baseAmount, promotionDiscount, couponDiscount, taxRate, taxableAmount,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        public BigDecimal afterPromotion() {
            return baseAmount.subtract(promotionDiscount).max(BigDecimal.ZERO);
        }
    }

    record ShippingQuote(String zoneName, String rateType, String courierProvider,
                          BigDecimal shippingFee, Integer etaMinDays, Integer etaMaxDays) {
    }

    record PricingResult(List<PricedLine> lines, BigDecimal subtotal, BigDecimal totalDiscount,
                          BigDecimal couponDiscount, BigDecimal totalTax, BigDecimal cgst,
                          BigDecimal sgst, BigDecimal igst, BigDecimal shippingFee, BigDecimal payable,
                          UUID couponId, String couponCode, ShippingQuote shippingQuote,
                          GstRegistrationResponse gst) {
    }
}
