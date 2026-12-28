package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Request to receive a quantity of stock.")
public record QuantityReceiptRequest(
        @Schema(description = "Supplier name.") String supplierName,
        @Schema(description = "Supplier invoice reference.") String invoiceReference,
        @Schema(description = "Warehouse ID.") UUID warehouseId,
        @Schema(description = "Catalog product ID.") @NotNull(message = "A catalog product is required for a quantity stock receipt") UUID catalogProductId,
        @Schema(description = "Variant key.") String variantKey,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Received quantity, 1 to 100000.") @NotNull(message = "Received quantity is required")
        @Min(value = 1, message = "Received quantity must be between 1 and 100000")
        @Max(value = 100000, message = "Received quantity must be between 1 and 100000")
        Integer quantity,
        @Schema(description = "Unit cost.") BigDecimal unitCost,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Optional notes.") String notes
) {
}
