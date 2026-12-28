package com.revocart.catalogsearch.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Wishlist item details.")
public record WishlistItemResponse(
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Product name.") String name,
        @Schema(description = "Brand name.") String brand,
        @Schema(description = "Category name.") String category,
        @Schema(description = "Product description.") String description,
        @Schema(description = "Product type.") String productType,
        @Schema(description = "Product price.") BigDecimal price,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Main image URL.") String imageUrl,
        @Schema(description = "Product specifications.") String specs,
        @Schema(description = "Product status.") String status,
        @Schema(description = "True if the product is featured.") boolean featured,
        @Schema(description = "Time when the product was added to the wishlist.") Instant savedAt) {
}
