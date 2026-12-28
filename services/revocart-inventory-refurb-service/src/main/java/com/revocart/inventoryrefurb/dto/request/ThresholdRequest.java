package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Schema(description = "Request to set a low-stock threshold.")
public record ThresholdRequest(
        @Schema(description = "Catalog product ID.") @NotNull(message = "Catalog product is required") UUID catalogProductId,
        @Schema(description = "Variant key.") String variantKey,
        @Schema(description = "Warehouse ID.") @NotNull(message = "Warehouse is required") UUID warehouseId,
        @Schema(description = "Low-stock threshold. Must not be negative.") @NotNull(message = "Low-stock threshold is required")
        @Min(value = 0, message = "Low-stock threshold cannot be negative")
        Integer lowStockThreshold
) {
}
