package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record StockTransferRequest(
        @NotNull(message = "Catalog product is required") UUID catalogProductId,
        String variantKey,
        @NotNull(message = "Source location is required") UUID fromWarehouseId,
        @NotNull(message = "Destination location is required") UUID toWarehouseId,
        @NotNull(message = "Transfer quantity is required") @Min(value = 1, message = "Transfer quantity must be greater than zero") Integer quantity,
        String note
) {
}
