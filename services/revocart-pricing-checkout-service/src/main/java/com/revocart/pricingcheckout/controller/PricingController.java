package com.revocart.pricingcheckout.controller;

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

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/pricing/tax-configurations")
    public ResponseEntity<List<PricingService.TaxConfigurationResponse>> listTax() {
        return ResponseEntity.ok(pricingService.listTaxConfigurations());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/pricing/tax-configurations")
    public ResponseEntity<PricingService.TaxConfigurationResponse> saveTax(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody PricingService.TaxConfigurationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pricingService.saveTaxConfiguration(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/admin/pricing/tax-configurations/{id}/active")
    public ResponseEntity<PricingService.TaxConfigurationResponse> setTaxActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(pricingService.setTaxActive(id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/pricing/gst-configuration")
    public ResponseEntity<PricingService.GstRegistrationResponse> getGst() {
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/admin/pricing/gst-configuration")
    public ResponseEntity<PricingService.GstRegistrationResponse> saveGst(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody PricingService.GstRegistrationRequest request) {
        return ResponseEntity.ok(pricingService.saveGstRegistration(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/promotions/coupons")
    public ResponseEntity<List<PricingService.CouponResponse>> listCoupons() {
        return ResponseEntity.ok(pricingService.listCoupons());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/promotions/coupons")
    public ResponseEntity<PricingService.CouponResponse> createCoupon(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody PricingService.CouponRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pricingService.createCoupon(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/admin/promotions/coupons/{id}/active")
    public ResponseEntity<PricingService.CouponResponse> setCouponActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(pricingService.setCouponActive(id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/promotions/rules")
    public ResponseEntity<List<PricingService.PromotionResponse>> listPromotions() {
        return ResponseEntity.ok(pricingService.listPromotions());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/promotions/rules")
    public ResponseEntity<PricingService.PromotionResponse> createPromotion(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody PricingService.PromotionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pricingService.createPromotion(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/admin/promotions/rules/{id}/active")
    public ResponseEntity<PricingService.PromotionResponse> setPromotionActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(pricingService.setPromotionActive(id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/pricing/shipping-zones")
    public ResponseEntity<List<PricingService.ShippingZoneResponse>> listZones() {
        return ResponseEntity.ok(pricingService.listShippingZones());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/pricing/shipping-zones")
    public ResponseEntity<PricingService.ShippingZoneResponse> createZone(
            @RequestBody PricingService.ShippingZoneRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pricingService.createShippingZone(request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/pricing/shipping-rates")
    public ResponseEntity<List<PricingService.ShippingRateResponse>> listRates(
            @RequestParam(required = false) UUID zoneId) {
        return ResponseEntity.ok(pricingService.listShippingRates(zoneId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/pricing/shipping-rates")
    public ResponseEntity<PricingService.ShippingRateResponse> createRate(
            @RequestBody PricingService.ShippingRateRequest request) {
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
    public ResponseEntity<PricingService.GstRegistrationResponse> publicGst() {
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @GetMapping("/internal/v1/pricing/gst-configuration")
    public ResponseEntity<PricingService.GstRegistrationResponse> internalGst(
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternal(token);
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @GetMapping("/internal/v1/pricing/tax-configurations")
    public ResponseEntity<List<PricingService.TaxConfigurationResponse>> internalTax(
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

    public record ShippingQuoteRequest(String pincode, String city, String state, BigDecimal subtotal) {
    }
}
