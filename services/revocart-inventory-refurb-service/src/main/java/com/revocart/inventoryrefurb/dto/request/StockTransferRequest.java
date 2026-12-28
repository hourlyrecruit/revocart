package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Schema(description = "Request to transfer stock between warehouses.")
public record StockTransferRequest(
        @Schema(description = "Catalog product ID.") @NotNull(message = "Catalog product is required") UUID catalogProductId,
        @Schema(description = "Variant key.") String variantKey,
        @Schema(description = "Source warehouse ID.") @NotNull(message = "Source location is required") UUID fromWarehouseId,
        @Schema(description = "Destination warehouse ID.") @NotNull(message = "Destination location is required") UUID toWarehouseId,
        @Schema(description = "Transfer quantity. Must be greater than zero.") @NotNull(message = "Transfer quantity is required") @Min(value = 1, message = "Transfer quantity must be greater than zero") Integer quantity,
        @Schema(description = "Optional note.") String note
) {
}
