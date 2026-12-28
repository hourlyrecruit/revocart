package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Cart item details.")
public record CartItemResponse(
        @Schema(description = "Cart item ID.") UUID id,
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Product name.") String name,
        @Schema(description = "Brand name.") String brand,
        @Schema(description = "Product image URL.") String imageUrl,
        @Schema(description = "Product type.") String productType,
        @Schema(description = "Unit price.") BigDecimal unitPrice,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Quantity.") int quantity,
        @Schema(description = "Line total.") BigDecimal lineTotal) {
}
