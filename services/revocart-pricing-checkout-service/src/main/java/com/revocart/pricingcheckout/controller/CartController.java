package com.revocart.pricingcheckout.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.pricingcheckout.dto.request.AddItemRequest;
import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.request.UpdateItemRequest;
import com.revocart.pricingcheckout.dto.response.CartResponse;
import com.revocart.pricingcheckout.dto.response.CheckoutPreviewResponse;
import com.revocart.pricingcheckout.exception.ErrorResponse;
import com.revocart.pricingcheckout.service.CartCheckoutService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "01 - Cart", description = "Manages buyer cart and checkout operations.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1")
public class CartController {

    private final CartCheckoutService cartCheckoutService;

    public CartController(CartCheckoutService cartCheckoutService) {
        this.cartCheckoutService = cartCheckoutService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cart returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get cart",
            description = """
                    PURPOSE:
                    Returns the authenticated buyer's current cart.

                    WHAT THIS API DOES:
                    Loads the cart and its items.

                    WHEN TO USE:
                    Use when displaying the cart.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/carts")
    public ResponseEntity<CartResponse> getCart(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(cartCheckoutService.getCart(userId(jwt)));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Item added to cart.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_QUANTITY.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PRODUCT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "PRODUCT_UNAVAILABLE or INSUFFICIENT_STOCK.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Add item",
            description = """
                    PURPOSE:
                    Adds a product to the authenticated buyer's cart.

                    WHAT THIS API DOES:
                    Validates the product and quantity, checks availability and stock, and updates the cart.

                    WHEN TO USE:
                    Use when a buyer adds a product to the cart.

                    IMPORTANT BUSINESS RULES:
                    - Quantity must be between 1 and 20.
                    - The product must be available.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cart item updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_QUANTITY.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "CART_ITEM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "PRODUCT_UNAVAILABLE or INSUFFICIENT_STOCK.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Update item",
            description = """
                    PURPOSE:
                    Updates the quantity of a cart item.

                    WHAT THIS API DOES:
                    Validates the quantity and updates the cart item.

                    WHEN TO USE:
                    Use when a buyer changes item quantities.

                    IMPORTANT BUSINESS RULES:
                    - Quantity must be between 1 and 20.
                    - The cart item must exist.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PatchMapping("/carts/items/{itemId}")
    public ResponseEntity<CartResponse> updateItem(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable UUID itemId,
                                                   @RequestBody UpdateItemRequest request) {
        return ResponseEntity.ok(cartCheckoutService.updateItem(userId(jwt), itemId,
                request.quantity() == null ? 0 : request.quantity()));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cart item removed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "CART_ITEM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Remove item",
            description = """
                    PURPOSE:
                    Removes an item from the cart.

                    WHAT THIS API DOES:
                    Deletes the cart item and returns the updated cart.

                    WHEN TO USE:
                    Use when a buyer removes an item.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @DeleteMapping("/carts/items/{itemId}")
    public ResponseEntity<CartResponse> removeItem(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable UUID itemId) {
        return ResponseEntity.ok(cartCheckoutService.removeItem(userId(jwt), itemId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cart cleared.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Clear cart",
            description = """
                    PURPOSE:
                    Removes all items from the cart.

                    WHAT THIS API DOES:
                    Clears the authenticated buyer's cart and returns the empty cart.

                    WHEN TO USE:
                    Use when a buyer clears the cart.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @DeleteMapping("/carts")
    public ResponseEntity<CartResponse> clearCart(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(cartCheckoutService.clearCart(userId(jwt)));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Checkout preview returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CheckoutPreviewResponse.class))),
            @ApiResponse(responseCode = "400", description = "CART_EMPTY or VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Preview checkout",
            description = """
                    PURPOSE:
                    Returns a checkout preview with pricing, taxes, shipping, and totals.

                    WHAT THIS API DOES:
                    Applies the coupon, fulfillment mode, and location details to the current cart and calculates totals.

                    WHEN TO USE:
                    Use before placing an order.

                    IMPORTANT BUSINESS RULES:
                    - The cart must not be empty.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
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

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Order placed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, CART_EMPTY or INVALID_FULFILLMENT_MODE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "CHECKOUT_IN_PROGRESS or INSUFFICIENT_STOCK.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "ORDER_SERVICE_ERROR, INVENTORY_SERVICE_ERROR or CATALOG_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "A required downstream service is unavailable.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Place order",
            description = """
                    PURPOSE:
                    Places an order from the authenticated buyer's cart.

                    WHAT THIS API DOES:
                    Validates the checkout request, reserves stock, creates the order, and clears the cart.

                    WHEN TO USE:
                    Use when the buyer confirms checkout.

                    IMPORTANT BUSINESS RULES:
                    - The cart must not be empty.
                    - An Idempotency-Key header may be used to prevent duplicate orders.
                    - Stock is reserved during checkout.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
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