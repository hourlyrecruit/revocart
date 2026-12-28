package com.revocart.catalogsearch.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Search result product.")
public record SearchProductResponse(
        @Schema(description = "Product ID.") UUID id,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Product name.") String name,
        @Schema(description = "Brand name.") String brand,
        @Schema(description = "Category name.") String category,
        @Schema(description = "Product model.") String model,
        @Schema(description = "Product description.") String description,
        @Schema(description = "Product type.") String productType,
        @Schema(description = "Current price.") BigDecimal price,
        @Schema(description = "Compare-at price, if set.") BigDecimal comparePrice,
        @Schema(description = "Discount percent, if set.") BigDecimal discountPercent,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Main image URL.") String imageUrl,
        @Schema(description = "True if the product is featured.") boolean featured,
        @Schema(description = "Product status.") String status) {
}
