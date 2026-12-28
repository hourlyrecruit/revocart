package com.revocart.pricingcheckout.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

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
import com.revocart.pricingcheckout.exception.ErrorResponse;
import com.revocart.pricingcheckout.service.PricingService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "03 - Pricing", description = "Manages pricing, tax, GST, coupon, promotion, and shipping configuration.")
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tax configurations returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = TaxConfigurationResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "List tax configurations",
            description = """
                    PURPOSE:
                    Returns all tax configurations.

                    WHAT THIS API DOES:
                    Lists stored tax configurations for administration.

                    WHEN TO USE:
                    Use when reviewing or editing tax settings.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @GetMapping("/admin/pricing/tax-configurations")
    public ResponseEntity<List<TaxConfigurationResponse>> listTax() {
        return ResponseEntity.ok(pricingService.listTaxConfigurations());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Tax configuration saved.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = TaxConfigurationResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Save tax configuration",
            description = """
                    PURPOSE:
                    Creates or updates a tax configuration.

                    WHAT THIS API DOES:
                    Validates the tax configuration request and stores it.

                    WHEN TO USE:
                    Use when configuring tax rates.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @PostMapping("/admin/pricing/tax-configurations")
    public ResponseEntity<TaxConfigurationResponse> saveTax(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody TaxConfigurationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pricingService.saveTaxConfiguration(actor(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tax configuration updated.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = TaxConfigurationResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TAX_CONFIGURATION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Set tax configuration active",
            description = """
                    PURPOSE:
                    Activates or deactivates a tax configuration.

                    WHAT THIS API DOES:
                    Updates the active flag of the specified tax configuration.

                    WHEN TO USE:
                    Use when enabling or disabling a tax configuration.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @PatchMapping("/admin/pricing/tax-configurations/{id}/active")
    public ResponseEntity<TaxConfigurationResponse> setTaxActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(pricingService.setTaxActive(id, Boolean.TRUE.equals(body.get("active"))));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "GST registration returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GstRegistrationResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "GST_CONFIGURATION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Get GST registration",
            description = """
                    PURPOSE:
                    Returns the GST registration configuration.

                    WHAT THIS API DOES:
                    Reads the stored GST registration details.

                    WHEN TO USE:
                    Use when reviewing GST settings.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @GetMapping("/admin/pricing/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> getGst() {
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "GST registration saved.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GstRegistrationResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Save GST registration",
            description = """
                    PURPOSE:
                    Saves the GST registration configuration.

                    WHAT THIS API DOES:
                    Validates and stores GST registration details.

                    WHEN TO USE:
                    Use when configuring GST.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @PutMapping("/admin/pricing/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> saveGst(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody GstRegistrationRequest request) {
        return ResponseEntity.ok(pricingService.saveGstRegistration(actor(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Coupons returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = CouponResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "List coupons",
            description = """
                    PURPOSE:
                    Returns all coupons.

                    WHAT THIS API DOES:
                    Lists stored coupons for administration.

                    WHEN TO USE:
                    Use when reviewing or editing coupons.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @GetMapping("/admin/promotions/coupons")
    public ResponseEntity<List<CouponResponse>> listCoupons() {
        return ResponseEntity.ok(pricingService.listCoupons());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Coupon created.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = CouponResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "COUPON_CODE_EXISTS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Create coupon",
            description = """
                    PURPOSE:
                    Creates a coupon.

                    WHAT THIS API DOES:
                    Validates and stores a coupon.

                    WHEN TO USE:
                    Use when creating a promotional coupon.

                    IMPORTANT BUSINESS RULES:
                    - Coupon codes must be unique.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @PostMapping("/admin/promotions/coupons")
    public ResponseEntity<CouponResponse> createCoupon(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody CouponRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pricingService.createCoupon(actor(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Coupon updated.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = CouponResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "COUPON_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Set coupon active",
            description = """
                    PURPOSE:
                    Activates or deactivates a coupon.

                    WHAT THIS API DOES:
                    Updates the active flag of the specified coupon.

                    WHEN TO USE:
                    Use when enabling or disabling a coupon.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @PatchMapping("/admin/promotions/coupons/{id}/active")
    public ResponseEntity<CouponResponse> setCouponActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(pricingService.setCouponActive(id, Boolean.TRUE.equals(body.get("active"))));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Promotions returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = PromotionResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "List promotion rules",
            description = """
                    PURPOSE:
                    Returns all promotion rules.

                    WHAT THIS API DOES:
                    Lists stored promotion rules for administration.

                    WHEN TO USE:
                    Use when reviewing or editing promotions.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @GetMapping("/admin/promotions/rules")
    public ResponseEntity<List<PromotionResponse>> listPromotions() {
        return ResponseEntity.ok(pricingService.listPromotions());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Promotion rule created.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = PromotionResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Create promotion rule",
            description = """
                    PURPOSE:
                    Creates a promotion rule.

                    WHAT THIS API DOES:
                    Validates and stores a promotion rule.

                    WHEN TO USE:
                    Use when creating an automatic promotion.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @PostMapping("/admin/promotions/rules")
    public ResponseEntity<PromotionResponse> createPromotion(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody PromotionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pricingService.createPromotion(actor(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Promotion rule updated.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = PromotionResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PROMOTION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Set promotion rule active",
            description = """
                    PURPOSE:
                    Activates or deactivates a promotion rule.

                    WHAT THIS API DOES:
                    Updates the active flag of the specified promotion rule.

                    WHEN TO USE:
                    Use when enabling or disabling a promotion rule.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @PatchMapping("/admin/promotions/rules/{id}/active")
    public ResponseEntity<PromotionResponse> setPromotionActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(pricingService.setPromotionActive(id, Boolean.TRUE.equals(body.get("active"))));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Shipping zones returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ShippingZoneResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "List shipping zones",
            description = """
                    PURPOSE:
                    Returns all shipping zones.

                    WHAT THIS API DOES:
                    Lists configured shipping zones.

                    WHEN TO USE:
                    Use when reviewing or editing shipping zones.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @GetMapping("/admin/pricing/shipping-zones")
    public ResponseEntity<List<ShippingZoneResponse>> listZones() {
        return ResponseEntity.ok(pricingService.listShippingZones());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Shipping zone created.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ShippingZoneResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Create shipping zone",
            description = """
                    PURPOSE:
                    Creates a shipping zone.

                    WHAT THIS API DOES:
                    Validates and stores a shipping zone.

                    WHEN TO USE:
                    Use when adding a shipping zone.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @PostMapping("/admin/pricing/shipping-zones")
    public ResponseEntity<ShippingZoneResponse> createZone(
            @RequestBody ShippingZoneRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pricingService.createShippingZone(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Shipping rates returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ShippingRateResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "List shipping rates",
            description = """
                    PURPOSE:
                    Returns shipping rates, optionally filtered by zone.

                    WHAT THIS API DOES:
                    Lists configured shipping rates for the requested zone.

                    WHEN TO USE:
                    Use when reviewing or editing shipping rates.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @GetMapping("/admin/pricing/shipping-rates")
    public ResponseEntity<List<ShippingRateResponse>> listRates(
            @RequestParam(required = false) UUID zoneId) {
        return ResponseEntity.ok(pricingService.listShippingRates(zoneId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Shipping rate created.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ShippingRateResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs PRICING_WRITE or PROMO_WRITE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SHIPPING_ZONE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")
    @Operation(summary = "Create shipping rate",
            description = """
                    PURPOSE:
                    Creates a shipping rate.

                    WHAT THIS API DOES:
                    Validates and stores a shipping rate.

                    WHEN TO USE:
                    Use when adding a shipping rate to a zone.

                    AUTHORIZATION:
                    Requires a valid bearer token with PRICING_WRITE or PROMO_WRITE.
                    """)
    @PostMapping("/admin/pricing/shipping-rates")
    public ResponseEntity<ShippingRateResponse> createRate(
            @RequestBody ShippingRateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pricingService.createShippingRate(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Shipping quote returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs the BUYER or ADMIN role.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyRole('BUYER', 'ADMIN')")
    @Operation(summary = "Quote shipping",
            description = """
                    PURPOSE:
                    Returns a shipping quote for an address and subtotal.

                    WHAT THIS API DOES:
                    Matches the location to a shipping zone and calculates the shipping charge.

                    WHEN TO USE:
                    Use during checkout or cart estimation.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER or ADMIN role.
                    """)
    @PostMapping("/pricing/shipping/quote")
    public ResponseEntity<Map<String, Object>> quoteShipping(@RequestBody ShippingQuoteRequest request) {
        if (request == null) {
            throw new com.revocart.pricingcheckout.exception.ApiException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Quote request is required.");
        }
        return ResponseEntity.ok(pricingService.quoteShipping(request.pincode(), request.city(), request.state(),
                request.subtotal()));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Public GST configuration returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GstRegistrationResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get public GST configuration",
            description = """
                    PURPOSE:
                    Returns the GST configuration for public pricing display.

                    WHAT THIS API DOES:
                    Reads the stored GST registration details.

                    WHEN TO USE:
                    Use when displaying GST information to buyers.

                    AUTHORIZATION:
                    Requires a valid bearer token.
                    """)
    @GetMapping("/pricing/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> publicGst() {
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "GST configuration returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GstRegistrationResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get internal GST configuration",
            description = """
                    PURPOSE:
                    Returns the GST configuration for internal callers.

                    WHAT THIS API DOES:
                    Reads the stored GST registration details.

                    WHEN TO USE:
                    Use from internal services that need GST data.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/internal/v1/pricing/gst-configuration")
    public ResponseEntity<GstRegistrationResponse> internalGst(
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternal(token);
        return ResponseEntity.ok(pricingService.getGstRegistration());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tax configurations returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = TaxConfigurationResponse.class)))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get internal tax configurations",
            description = """
                    PURPOSE:
                    Returns tax configurations for internal callers.

                    WHAT THIS API DOES:
                    Lists stored tax configurations.

                    WHEN TO USE:
                    Use from internal services that need tax data.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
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