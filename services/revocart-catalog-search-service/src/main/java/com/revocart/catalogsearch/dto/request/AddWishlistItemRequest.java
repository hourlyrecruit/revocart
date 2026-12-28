package com.revocart.catalogsearch.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Schema(description = "Request to add a product to the wishlist.")
public record AddWishlistItemRequest(
        @Schema(description = "Product ID to add to the wishlist. Required.")
        @NotNull(message = "Product is required") UUID productId) {
}
