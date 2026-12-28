package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Schema(description = "Purchase order item to create.")
public record ItemRequest(
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Item description.") String description,
        @Schema(description = "Device category.") String deviceCategory,
        @Schema(description = "Brand.") String brand,
        @Schema(description = "Model.") String model,
        @Schema(description = "Condition grade.") String conditionGrade,
        @Schema(description = "Serial numbers.") List<String> serialNumbers,
        @Schema(description = "IMEI numbers.") List<String> imeiNumbers,
        @Schema(description = "Quantity ordered.") Integer quantityOrdered,
        @Schema(description = "Unit cost.") BigDecimal unitCost,
        @Schema(description = "Tax rate.") BigDecimal taxRate) {
}
