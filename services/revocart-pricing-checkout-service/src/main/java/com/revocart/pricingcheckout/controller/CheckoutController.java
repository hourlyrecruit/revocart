package com.revocart.pricingcheckout.controller;

import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.response.CheckoutResponse;
import com.revocart.pricingcheckout.dto.response.CheckoutSummary;
import com.revocart.pricingcheckout.security.CallerIdentity;
import com.revocart.pricingcheckout.service.CheckoutService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/checkout")
@PreAuthorize("hasRole('BUYER')")
@Validated
public class CheckoutController {
    private final CheckoutService checkout;
    private final CallerIdentity callerIdentity;

    public CheckoutController(CheckoutService checkout, CallerIdentity callerIdentity) {
        this.checkout = checkout; this.callerIdentity = callerIdentity;
    }

    @PostMapping("/preview")
    public CheckoutSummary preview(Authentication authentication, @Valid @RequestBody CheckoutRequest request) {
        return checkout.preview(callerIdentity.userId(authentication), request);
    }

    @PostMapping("/confirm")
    public CheckoutResponse confirm(Authentication authentication,
                                    @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String key,
                                    @Valid @RequestBody CheckoutRequest request) {
        return checkout.confirm(callerIdentity.userId(authentication), key, request);
    }
}
