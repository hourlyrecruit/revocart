package com.revocart.inventoryrefurb.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record StockItemResponse(
        UUID id,
        UUID catalogProductId,
        String variantKey,
        UUID warehouseId,
        String warehouseCode,
        String sku,
        int onHandQuantity,
        int reservedQuantity,
        int availableQuantity,
        int lowStockThreshold,
        int effectiveLowStockThreshold,
        BigDecimal lastUnitCost,
        String currency,
        Instant updatedAt
) {
}
