package com.revocart.pricingcheckout.controller;

import com.revocart.pricingcheckout.dto.request.CouponRequest;
import com.revocart.pricingcheckout.dto.request.GstRegistrationRequest;
import com.revocart.pricingcheckout.dto.request.PromotionRequest;
import com.revocart.pricingcheckout.dto.request.ShippingQuoteRequest;
import com.revocart.pricingcheckout.dto.request.ShippingRateRequest;
import com.revocart.pricingcheckout.dto.request.ShippingZoneRequest;
import com.revocart.pricingcheckout.dto.request.TaxConfigurationRequest;
import com.revocart.pricingcheckout.dto.response.CouponResponse;
import com.revocart.pricingcheckout.dto.response.GstRegistrationResponse;
import com.revocart.pricingcheckout.dto.response.PromotionResponse;
import com.revocart.pricingcheckout.dto.response.ShippingRateResponse;
import com.revocart.pricingcheckout.dto.response.ShippingZoneResponse;
import com.revocart.pricingcheckout.dto.response.TaxConfigurationResponse;
import com.revocart.pricingcheckout.service.PricingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class PricingController {

    private final PricingService pricingService;
    private final String internalToken;

    public PricingController(PricingService pricingService,
                             @org.springframework.beans.factory.annotation.Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.pricingService = pricingService;
        this.internalToken = internalToken;
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @GetMapping("/admin/pricing/tax-configurations")
    public ResponseEntity<List<TaxConfigurationResponse>> listTax() {
        return ResponseEntity.ok(pricingService.listTaxConfigurations());
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @PostMapping("/admin/pricing/tax-configurations")
    public ResponseEntity<TaxConfigurationResponse> saveTax(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody TaxConfigurationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pricingService.saveTaxConfiguration(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @PatchMapping("/admin/pricing/tax-configurations/{id}/active")
    public ResponseEntity<TaxConfigurationResponse> setTaxActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(pricingService.setTaxActive(id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @GetMapping("/admin/pricing/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> getGst() {
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @PutMapping("/admin/pricing/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> saveGst(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody GstRegistrationRequest request) {
        return ResponseEntity.ok(pricingService.saveGstRegistration(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @GetMapping("/admin/promotions/coupons")
    public ResponseEntity<List<CouponResponse>> listCoupons() {
        return ResponseEntity.ok(pricingService.listCoupons());
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @PostMapping("/admin/promotions/coupons")
    public ResponseEntity<CouponResponse> createCoupon(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody CouponRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pricingService.createCoupon(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @PatchMapping("/admin/promotions/coupons/{id}/active")
    public ResponseEntity<CouponResponse> setCouponActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(pricingService.setCouponActive(id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @GetMapping("/admin/promotions/rules")
    public ResponseEntity<List<PromotionResponse>> listPromotions() {
        return ResponseEntity.ok(pricingService.listPromotions());
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @PostMapping("/admin/promotions/rules")
    public ResponseEntity<PromotionResponse> createPromotion(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody PromotionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pricingService.createPromotion(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @PatchMapping("/admin/promotions/rules/{id}/active")
    public ResponseEntity<PromotionResponse> setPromotionActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(pricingService.setPromotionActive(id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @GetMapping("/admin/pricing/shipping-zones")
    public ResponseEntity<List<ShippingZoneResponse>> listZones() {
        return ResponseEntity.ok(pricingService.listShippingZones());
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @PostMapping("/admin/pricing/shipping-zones")
    public ResponseEntity<ShippingZoneResponse> createZone(
            @RequestBody ShippingZoneRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pricingService.createShippingZone(request));
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @GetMapping("/admin/pricing/shipping-rates")
    public ResponseEntity<List<ShippingRateResponse>> listRates(
            @RequestParam(required = false) UUID zoneId) {
        return ResponseEntity.ok(pricingService.listShippingRates(zoneId));
    }

    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @PostMapping("/admin/pricing/shipping-rates")
    public ResponseEntity<ShippingRateResponse> createRate(
            @RequestBody ShippingRateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pricingService.createShippingRate(request));
    }

    @PreAuthorize("hasAnyRole('BUYER', 'ADMIN')")
    @PostMapping("/pricing/shipping/quote")
    public ResponseEntity<Map<String, Object>> quoteShipping(@RequestBody ShippingQuoteRequest request) {
        if (request == null) {
            throw new com.revocart.pricingcheckout.exception.ApiException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Quote request is required.");
        }
        return ResponseEntity.ok(pricingService.quoteShipping(request.pincode(), request.city(), request.state(),
                request.subtotal()));
    }

    @GetMapping("/pricing/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> publicGst() {
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @GetMapping("/internal/v1/pricing/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> internalGst(
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternal(token);
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @GetMapping("/internal/v1/pricing/tax-configurations")
    public ResponseEntity<List<TaxConfigurationResponse>> internalTax(
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternal(token);
        return ResponseEntity.ok(pricingService.listTaxConfigurations());
    }

    private void verifyInternal(String token) {
        if (token == null || !java.security.MessageDigest.isEqual(
                internalToken.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                token.getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            throw new com.revocart.pricingcheckout.exception.ApiException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID",
                    "Internal service token is invalid.");
        }
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }

}
