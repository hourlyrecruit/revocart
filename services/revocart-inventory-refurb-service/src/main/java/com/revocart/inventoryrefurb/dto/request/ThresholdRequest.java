package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ThresholdRequest(
        @NotNull(message = "Catalog product is required") UUID catalogProductId,
        String variantKey,
        @NotNull(message = "Warehouse is required") UUID warehouseId,
        @NotNull(message = "Low-stock threshold is required")
        @Min(value = 0, message = "Low-stock threshold cannot be negative")
        Integer lowStockThreshold
) {
}
