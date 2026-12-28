package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Stock item details.")
public record StockItemResponse(
        @Schema(description = "Stock item ID.") UUID id,
        @Schema(description = "Catalog product ID.") UUID catalogProductId,
        @Schema(description = "Variant key.") String variantKey,
        @Schema(description = "Warehouse ID.") UUID warehouseId,
        @Schema(description = "Warehouse code.") String warehouseCode,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Quantity on hand.") int onHandQuantity,
        @Schema(description = "Reserved quantity.") int reservedQuantity,
        @Schema(description = "Available quantity.") int availableQuantity,
        @Schema(description = "Low-stock threshold.") int lowStockThreshold,
        @Schema(description = "Effective low-stock threshold.") int effectiveLowStockThreshold,
        @Schema(description = "Last unit cost.") BigDecimal lastUnitCost,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Last update time.") Instant updatedAt
) {
}
