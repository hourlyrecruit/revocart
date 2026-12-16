package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record StockAdjustmentRequest(
        @NotNull(message = "Catalog product is required") UUID catalogProductId,
        String variantKey,
        @NotNull(message = "Warehouse is required") UUID warehouseId,
        @NotNull(message = "Adjustment quantity is required") Integer quantityDelta,
        BigDecimal unitCost,
        String reason,
        String referenceType,
        UUID referenceId
) {
}
