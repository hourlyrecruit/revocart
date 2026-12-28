package com.revocart.pricingcheckout.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.pricingcheckout.dto.response.CouponResponse;
import com.revocart.pricingcheckout.dto.response.PromotionResponse;
import com.revocart.pricingcheckout.exception.ApiException;
import com.revocart.pricingcheckout.exception.ErrorResponse;
import com.revocart.pricingcheckout.service.PricingService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "02 - Internal Promotion", description = "Manages internal promotion offer operations.")
@RestController
@RequestMapping("/internal/v1/promotions")
public class InternalPromotionController {

    private final PricingService pricingService;
    private final String internalToken;

    public InternalPromotionController(PricingService pricingService,
                                       @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.pricingService = pricingService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Promotion offers returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = Map.class)))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List promotion offers",
            description = """
                    PURPOSE:
                    Returns all coupons and promotion rules as offers for internal callers.

                    WHAT THIS API DOES:
                    Maps coupons and promotion rules to a shared offer format.

                    WHEN TO USE:
                    Use from internal services that need offer data.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/offers")
    public ResponseEntity<List<Map<String, Object>>> listOffers(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternal(token);
        List<Map<String, Object>> offers = new ArrayList<>();
        for (CouponResponse coupon : pricingService.listCoupons()) {
            offers.add(couponOffer(coupon));
        }
        for (PromotionResponse promotion : pricingService.listPromotions()) {
            offers.add(promotionOffer(promotion));
        }
        return ResponseEntity.ok(offers);
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Offer active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "COUPON_NOT_FOUND or PROMOTION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Set offer active",
            description = """
                    PURPOSE:
                    Activates or deactivates an offer for internal callers.

                    WHAT THIS API DOES:
                    Tries to update a coupon first, then a promotion rule with the same ID.

                    WHEN TO USE:
                    Use from internal services that manage offer visibility.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/offers/{id}/active")
    public ResponseEntity<Map<String, Object>> setOfferActive(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        verifyInternal(token);
        boolean active = body != null && Boolean.TRUE.equals(body.get("active"));
        try {
            return ResponseEntity.ok(couponOffer(pricingService.setCouponActive(id, active)));
        } catch (ApiException ex) {
            if (!"COUPON_NOT_FOUND".equals(ex.getCode())) {
                throw ex;
            }
            return ResponseEntity.ok(promotionOffer(pricingService.setPromotionActive(id, active)));
        }
    }

    private Map<String, Object> couponOffer(CouponResponse coupon) {
        Map<String, Object> offer = baseOffer(coupon.id(), coupon.code(), coupon.description(),
                coupon.discountType(), coupon.discountValue(), coupon.minOrderAmount(),
                coupon.maxDiscountAmount(), coupon.startsAt(), coupon.endsAt(), coupon.active());
        offer.put("type", "COUPON");
        offer.put("code", coupon.code());
        return offer;
    }

    private Map<String, Object> promotionOffer(PromotionResponse promotion) {
        Map<String, Object> offer = baseOffer(promotion.id(), promotion.name(), "",
                promotion.discountType(), promotion.discountValue(), null,
                promotion.maxDiscountAmount(), promotion.startsAt(), promotion.endsAt(), promotion.active());
        offer.put("type", "PROMOTION");
        offer.put("code", "");
        return offer;
    }

    private Map<String, Object> baseOffer(UUID id, String title, String description, String discountType,
                                          java.math.BigDecimal discountValue, java.math.BigDecimal min,
                                          java.math.BigDecimal cap, java.time.Instant startsAt,
                                          java.time.Instant endsAt, boolean active) {
        Map<String, Object> offer = new LinkedHashMap<>();
        offer.put("id", id);
        offer.put("title", title);
        offer.put("description", description == null ? "" : description);
        offer.put("mode", "PERCENT".equalsIgnoreCase(discountType) ? "PERCENT" : "FLAT");
        offer.put("amount", discountValue);
        offer.put("min", min == null ? 0 : min);
        offer.put("cap", cap == null ? 0 : cap);
        offer.put("startsAt", dateOnly(startsAt));
        offer.put("endsAt", dateOnly(endsAt));
        offer.put("featured", false);
        offer.put("status", active ? "ACTIVE" : "INACTIVE");
        return offer;
    }

    private String dateOnly(java.time.Instant instant) {
        return instant == null ? null : instant.toString().substring(0, 10);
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