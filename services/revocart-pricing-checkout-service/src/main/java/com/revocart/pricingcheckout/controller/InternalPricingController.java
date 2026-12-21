package com.revocart.pricingcheckout.controller;

import com.revocart.pricingcheckout.dto.response.GstRegistrationResponse;
import com.revocart.pricingcheckout.dto.response.TaxConfigurationResponse;
import com.revocart.pricingcheckout.exception.ApiException;
import com.revocart.pricingcheckout.service.PricingService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/** Service-to-service pricing endpoints, served outside the public /api/v1 prefix. */
@RestController
@RequestMapping("/internal/v1/pricing")
public class InternalPricingController {

    private final PricingService pricingService;
    private final String internalToken;

    public InternalPricingController(PricingService pricingService,
                                     @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.pricingService = pricingService;
        this.internalToken = internalToken;
    }

    @GetMapping("/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> internalGst(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternal(token);
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @GetMapping("/tax-configurations")
    public ResponseEntity<List<TaxConfigurationResponse>> internalTax(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternal(token);
        return ResponseEntity.ok(pricingService.listTaxConfigurations());
    }

    private void verifyInternal(String token) {
        if (token == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID",
                    "Internal service token is invalid.");
        }
    }
}
