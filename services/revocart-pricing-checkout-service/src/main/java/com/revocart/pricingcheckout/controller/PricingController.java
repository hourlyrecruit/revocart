package com.revocart.pricingcheckout.controller;

import com.revocart.pricingcheckout.dto.request.CreatePromotionRequest;
import com.revocart.pricingcheckout.dto.request.SetPriceRequest;
import com.revocart.pricingcheckout.dto.response.PriceResponse;
import com.revocart.pricingcheckout.dto.response.PromotionResponse;
import com.revocart.pricingcheckout.security.CallerIdentity;
import com.revocart.pricingcheckout.service.PricingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@Validated
public class PricingController {
    private final PricingService pricing;
    private final CallerIdentity callerIdentity;

    public PricingController(PricingService pricing, CallerIdentity callerIdentity) {
        this.pricing = pricing; this.callerIdentity = callerIdentity;
    }

    @GetMapping("/api/v1/pricing/products/{productId}")
    public PriceResponse getPrice(@PathVariable UUID productId) {
        return pricing.activePrice(productId);
    }

    @PutMapping("/api/v1/admin/pricing/products/{productId}")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('PRICING_WRITE')")
    public PriceResponse setPrice(@PathVariable UUID productId, @Valid @RequestBody SetPriceRequest request,
                                  Authentication authentication) {
        return pricing.setPrice(productId, callerIdentity.userId(authentication), request);
    }

    @PostMapping("/api/v1/admin/promotions")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('PROMO_WRITE')")
    public PromotionResponse createPromotion(@Valid @RequestBody CreatePromotionRequest request,
                                             @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String key,
                                             Authentication authentication) {
        return pricing.createPromotion(request, key, callerIdentity.userId(authentication));
    }
}
