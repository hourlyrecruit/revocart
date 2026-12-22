package com.revocart.pricingcheckout.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.pricingcheckout.dto.request.AddItemRequest;
import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.request.UpdateItemRequest;
import com.revocart.pricingcheckout.dto.response.CartResponse;
import com.revocart.pricingcheckout.dto.response.CheckoutPreviewResponse;
import com.revocart.pricingcheckout.service.CartCheckoutService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@Tag(name = "01 - Cart", description = "Manages Cart operations for this service.")
@RestController
@RequestMapping("/api/v1")
public class CartController {

    private final CartCheckoutService cartCheckoutService;

    public CartController(CartCheckoutService cartCheckoutService) {
        this.cartCheckoutService = cartCheckoutService;
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get cart")
    @GetMapping("/carts")
    public ResponseEntity<CartResponse> getCart(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(cartCheckoutService.getCart(userId(jwt)));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Add item")
    @PostMapping("/carts/items")
    public ResponseEntity<CartResponse> addItem(@AuthenticationPrincipal Jwt jwt,
                                                                    @RequestBody AddItemRequest request) {
        if (request.productId() == null) {
            throw new com.revocart.pricingcheckout.exception.ApiException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Product is required.");
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cartCheckoutService.addItem(userId(jwt), request.productId(),
                        request.quantity() == null ? 1 : request.quantity()));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Update item")
    @PatchMapping("/carts/items/{itemId}")
    public ResponseEntity<CartResponse> updateItem(@AuthenticationPrincipal Jwt jwt,
                                                                       @PathVariable UUID itemId,
                                                                       @RequestBody UpdateItemRequest request) {
        return ResponseEntity.ok(cartCheckoutService.updateItem(userId(jwt), itemId,
                request.quantity() == null ? 0 : request.quantity()));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Remove item")
    @DeleteMapping("/carts/items/{itemId}")
    public ResponseEntity<CartResponse> removeItem(@AuthenticationPrincipal Jwt jwt,
                                                                       @PathVariable UUID itemId) {
        return ResponseEntity.ok(cartCheckoutService.removeItem(userId(jwt), itemId));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Clear cart")
    @DeleteMapping("/carts")
    public ResponseEntity<CartResponse> clearCart(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(cartCheckoutService.clearCart(userId(jwt)));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Preview")
    @GetMapping("/checkout/preview")
    public ResponseEntity<CheckoutPreviewResponse> preview(
            @AuthenticationPrincipal Jwt jwt,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String couponCode,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String fulfillmentMode,
            @org.springframework.web.bind.annotation.RequestParam(required = false) UUID storeId,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String state,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String city,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String pincode) {
        return ResponseEntity.ok(cartCheckoutService.preview(userId(jwt), couponCode, fulfillmentMode,
                storeId, state, city, pincode));
    }

    @PreAuthorize("hasRole('BUYER')")
    @PostMapping("/checkout/orders")
    public ResponseEntity<Map<String, Object>> placeOrder(
            @AuthenticationPrincipal Jwt jwt,
            @org.springframework.web.bind.annotation.RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody CheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cartCheckoutService.placeOrder(userId(jwt), request, idempotencyKey));
    }

    private UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

}
