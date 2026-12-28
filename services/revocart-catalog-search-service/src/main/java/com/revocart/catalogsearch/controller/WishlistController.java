package com.revocart.catalogsearch.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.catalogsearch.dto.request.AddWishlistItemRequest;
import com.revocart.catalogsearch.dto.response.WishlistItemResponse;
import com.revocart.catalogsearch.exception.ErrorResponse;
import com.revocart.catalogsearch.service.WishlistService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "05 - Wishlist", description = "Manages buyer wishlist operations.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/wishlist")
@PreAuthorize("hasRole('BUYER')")
public class WishlistController {

    private final WishlistService wishlistService;

    public WishlistController(WishlistService wishlistService) {
        this.wishlistService = wishlistService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Wishlist items returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = WishlistItemResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List wishlist items",
            description = """
                    PURPOSE:
                    Returns the authenticated buyer's wishlist.

                    WHAT THIS API DOES:
                    Lists wishlist items for the caller.

                    WHEN TO USE:
                    Use when displaying a buyer's wishlist.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping
    public ResponseEntity<List<WishlistItemResponse>> list(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(wishlistService.list(userId(jwt)));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Wishlist item added.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = WishlistItemResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PRODUCT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "PRODUCT_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Add wishlist item",
            description = """
                    PURPOSE:
                    Adds a product to the authenticated buyer's wishlist.

                    WHAT THIS API DOES:
                    Validates the product and adds it to the wishlist.

                    WHEN TO USE:
                    Use when a buyer saves a product.

                    IMPORTANT BUSINESS RULES:
                    - The product must exist and be available.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping("/items")
    public ResponseEntity<WishlistItemResponse> add(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AddWishlistItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(wishlistService.add(userId(jwt), request.productId()));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Wishlist item removed."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WISHLIST_ITEM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Remove wishlist item",
            description = """
                    PURPOSE:
                    Removes a product from the authenticated buyer's wishlist.

                    WHAT THIS API DOES:
                    Deletes the wishlist entry for the product.

                    WHEN TO USE:
                    Use when a buyer removes a saved product.

                    IMPORTANT BUSINESS RULES:
                    - The wishlist item must exist.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @DeleteMapping("/items/{productId}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId) {
        wishlistService.remove(userId(jwt), productId);
        return ResponseEntity.noContent().build();
    }

    private UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

}