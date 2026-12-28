package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to receive supplier stock.")
public record SupplierStockRequest(
        @Schema(description = "Supplier name, up to 160 characters.") @NotBlank(message = "Supplier name is required") @Size(max = 160) String supplierName,
        @Schema(description = "Supplier invoice reference.") String invoiceReference,
        @Schema(description = "Warehouse ID.") UUID warehouseId,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "Supplier stock items. Must not be empty.") @NotEmpty(message = "At least one supplier stock item is required") List<@Valid SupplierStockItem> items
) {
}
