package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Supplier stock receipt details.")
public record SupplierReceiptResponse(
        @Schema(description = "Receipt ID.") UUID id,
        @Schema(description = "Human-readable receipt reference.") String receiptReference,
        @Schema(description = "Supplier name.") String supplierName,
        @Schema(description = "Supplier invoice reference.") String invoiceReference,
        @Schema(description = "Warehouse ID.") UUID warehouseId,
        @Schema(description = "Total received units.") int totalUnits,
        @Schema(description = "Device IDs in the receipt.") List<UUID> deviceIds,
        @Schema(description = "Creation time.") Instant createdAt
) {
}
