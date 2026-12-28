package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Quantity stock receipt result.")
public record QuantityReceiptResponse(
        @Schema(description = "Stock item ID.") UUID stockItemId,
        @Schema(description = "Receipt ID.") UUID receiptId,
        @Schema(description = "Human-readable receipt reference.") String receiptReference,
        @Schema(description = "Warehouse ID.") UUID warehouseId,
        @Schema(description = "Received quantity.") int quantity,
        @Schema(description = "Quantity on hand after the receipt.") int onHandAfter,
        @Schema(description = "Creation time.") Instant createdAt
) {
}
