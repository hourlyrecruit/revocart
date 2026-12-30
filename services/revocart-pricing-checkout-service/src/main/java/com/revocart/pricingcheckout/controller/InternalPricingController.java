package com.revocart.pricingcheckout.controller;

import com.revocart.pricingcheckout.dto.response.GstRegistrationResponse;
import com.revocart.pricingcheckout.dto.response.TaxConfigurationResponse;
import com.revocart.pricingcheckout.exception.ApiException;
import com.revocart.pricingcheckout.exception.ErrorResponse;
import com.revocart.pricingcheckout.service.PricingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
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

@Tag(name = "03 - Internal Pricing", description = "Internal pricing endpoints for other RevoCart services.")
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "GST configuration returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GstRegistrationResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get internal GST configuration",
            description = "Returns the stored GST registration details for internal callers. Requires a valid X-Internal-Token header.")
    @GetMapping("/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> internalGst(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternal(token);
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tax configurations returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = TaxConfigurationResponse.class)))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get internal tax configurations",
            description = "Lists stored tax configurations for internal callers. Requires a valid X-Internal-Token header.")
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
