package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Request to adjust stock quantity.")
public record StockAdjustmentRequest(
        @Schema(description = "Catalog product ID.") @NotNull(message = "Catalog product is required") UUID catalogProductId,
        @Schema(description = "Variant key.") String variantKey,
        @Schema(description = "Warehouse ID.") @NotNull(message = "Warehouse is required") UUID warehouseId,
        @Schema(description = "Adjustment quantity delta.") @NotNull(message = "Adjustment quantity is required") Integer quantityDelta,
        @Schema(description = "Unit cost.") BigDecimal unitCost,
        @Schema(description = "Adjustment reason.") String reason,
        @Schema(description = "Reference type.") String referenceType,
        @Schema(description = "Reference ID.") UUID referenceId
) {
}
