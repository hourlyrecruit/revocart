package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Purchase order item details.")
public record PurchaseOrderItemResponse(
        @Schema(description = "Purchase order item ID.") UUID id,
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Item description.") String description,
        @Schema(description = "Device category.") String deviceCategory,
        @Schema(description = "Brand.") String brand,
        @Schema(description = "Model.") String model,
        @Schema(description = "Condition grade.") String conditionGrade,
        @Schema(description = "Quantity ordered.") int quantityOrdered,
        @Schema(description = "Quantity received.") int quantityReceived,
        @Schema(description = "Unit cost.") BigDecimal unitCost,
        @Schema(description = "Tax rate.") BigDecimal taxRate,
        @Schema(description = "Line total.") BigDecimal lineTotal) {
}
