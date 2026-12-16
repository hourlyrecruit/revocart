package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record SupplierStockRequest(
        @NotBlank(message = "Supplier name is required") @Size(max = 160) String supplierName,
        String invoiceReference,
        UUID warehouseId,
        String notes,
        @NotEmpty(message = "At least one supplier stock item is required") List<@Valid SupplierStockItem> items
) {
}
