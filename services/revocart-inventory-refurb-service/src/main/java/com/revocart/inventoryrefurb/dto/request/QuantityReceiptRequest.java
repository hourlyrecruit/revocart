package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record QuantityReceiptRequest(
        String supplierName,
        String invoiceReference,
        UUID warehouseId,
        @NotNull(message = "A catalog product is required for a quantity stock receipt") UUID catalogProductId,
        String variantKey,
        String sku,
        @NotNull(message = "Received quantity is required")
        @Min(value = 1, message = "Received quantity must be between 1 and 100000")
        @Max(value = 100000, message = "Received quantity must be between 1 and 100000")
        Integer quantity,
        BigDecimal unitCost,
        String currency,
        String notes
) {
}
