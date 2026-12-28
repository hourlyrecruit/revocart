package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Order item to create.")
public record OrderItemRequest(
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Product name.") String name,
        @Schema(description = "Product image URL.") String imageUrl,
        @Schema(description = "Product type.") String productType,
        @Schema(description = "Unit price.") BigDecimal unitPrice,
        @Schema(description = "Quantity.") Integer quantity,
        @Schema(description = "Line total.") BigDecimal lineTotal,
        @Schema(description = "HSN or SAC code.") String hsnSac,
        @Schema(description = "GST rate.") BigDecimal gstRate,
        @Schema(description = "Product category.") String category) {
    public OrderItemRequest(UUID productId, String sku, String name, String imageUrl, String productType,
                            BigDecimal unitPrice, Integer quantity, BigDecimal lineTotal) {
        this(productId, sku, name, imageUrl, productType, unitPrice, quantity, lineTotal, null, null, null);
    }
    public OrderItemRequest(UUID productId, String sku, String name, String imageUrl, String productType,
                            BigDecimal unitPrice, Integer quantity, BigDecimal lineTotal, String hsnSac, BigDecimal gstRate) {
        this(productId, sku, name, imageUrl, productType, unitPrice, quantity, lineTotal, hsnSac, gstRate, null);
    }
}
