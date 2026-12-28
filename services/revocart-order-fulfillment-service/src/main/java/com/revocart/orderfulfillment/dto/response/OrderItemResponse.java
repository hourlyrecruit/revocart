package com.revocart.orderfulfillment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Order item details.")
public record OrderItemResponse(
        @Schema(description = "Order item ID.") UUID id,
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Product name.") String name,
        @Schema(description = "Product image URL.") String imageUrl,
        @Schema(description = "Product type.") String productType,
        @Schema(description = "Unit price.") BigDecimal unitPrice,
        @Schema(description = "Quantity.") int quantity,
        @Schema(description = "Line total.") BigDecimal lineTotal,
        @Schema(description = "Product category.") String category) {
    public OrderItemResponse(UUID id, UUID productId, String sku, String name, String imageUrl,
                             String productType, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
        this(id, productId, sku, name, imageUrl, productType, unitPrice, quantity, lineTotal, null);
    }
}
