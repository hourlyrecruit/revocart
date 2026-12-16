package com.revocart.pricingcheckout.service.impl;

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
import com.revocart.pricingcheckout.repository.PricingRepository;
import com.revocart.pricingcheckout.service.PricingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PricingServiceImpl implements PricingService {

    private final PricingRepository repository;

    public PricingServiceImpl(PricingRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public TaxConfigurationResponse saveTaxConfiguration(UUID actorId, TaxConfigurationRequest request) {
        return repository.saveTaxConfiguration(actorId, request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaxConfigurationResponse> listTaxConfigurations() {
        return repository.listTaxConfigurations();
    }

    @Override
    @Transactional(readOnly = true)
    public TaxConfigurationResponse getTaxConfiguration(UUID id) {
        return repository.getTaxConfiguration(id);
    }

    @Override
    @Transactional
    public TaxConfigurationResponse setTaxActive(UUID id, boolean active) {
        return repository.setTaxActive(id, active);
    }

    @Override
    @Transactional
    public GstRegistrationResponse saveGstRegistration(UUID actorId, GstRegistrationRequest request) {
        return repository.saveGstRegistration(actorId, request);
    }

    @Override
    @Transactional(readOnly = true)
    public GstRegistrationResponse getGstRegistration() {
        return repository.getGstRegistration();
    }

    @Override
    @Transactional
    public CouponResponse createCoupon(UUID actorId, CouponRequest request) {
        return repository.createCoupon(actorId, request);
    }

    @Override
    @Transactional
    public CouponResponse setCouponActive(UUID id, boolean active) {
        return repository.setCouponActive(id, active);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CouponResponse> listCoupons() {
        return repository.listCoupons();
    }

    @Override
    @Transactional(readOnly = true)
    public CouponResponse getCoupon(UUID id) {
        return repository.getCoupon(id);
    }

    @Override
    @Transactional
    public PromotionResponse createPromotion(UUID actorId, PromotionRequest request) {
        return repository.createPromotion(actorId, request);
    }

    @Override
    @Transactional
    public PromotionResponse setPromotionActive(UUID id, boolean active) {
        return repository.setPromotionActive(id, active);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PromotionResponse> listPromotions() {
        return repository.listPromotions();
    }

    @Override
    @Transactional(readOnly = true)
    public PromotionResponse getPromotion(UUID id) {
        return repository.getPromotion(id);
    }

    @Override
    @Transactional
    public ShippingZoneResponse createShippingZone(ShippingZoneRequest request) {
        return repository.createShippingZone(request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShippingZoneResponse> listShippingZones() {
        return repository.listShippingZones();
    }

    @Override
    @Transactional(readOnly = true)
    public ShippingZoneResponse getShippingZone(UUID id) {
        return repository.getShippingZone(id);
    }

    @Override
    @Transactional
    public ShippingRateResponse createShippingRate(ShippingRateRequest request) {
        return repository.createShippingRate(request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShippingRateResponse> listShippingRates(UUID zoneId) {
        return repository.listShippingRates(zoneId);
    }

    @Override
    @Transactional(readOnly = true)
    public ShippingRateResponse getShippingRate(UUID id) {
        return repository.getShippingRate(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> quoteShipping(String pincode, String city, String state, BigDecimal subtotal) {
        return repository.quoteShipping(pincode, city, state, subtotal);
    }

    @Override
    public PricingResult price(List<LineInput> lines, String couponCode, UUID userId,
                               String fulfillmentMode, String state, String city, String pincode) {
        return repository.price(lines, couponCode, userId, fulfillmentMode, state, city, pincode);
    }

    @Override
    public CouponRedemptionResponse reserveCoupon(UUID couponId, UUID userId, String checkoutReference,
                                                  BigDecimal discountAmount) {
        return repository.reserveCoupon(couponId, userId, checkoutReference, discountAmount);
    }

    @Override
    public void confirmCoupon(String checkoutReference, UUID orderId) {
        repository.confirmCoupon(checkoutReference, orderId);
    }

    @Override
    public void cancelCoupon(String checkoutReference) {
        repository.cancelCoupon(checkoutReference);
    }
}
