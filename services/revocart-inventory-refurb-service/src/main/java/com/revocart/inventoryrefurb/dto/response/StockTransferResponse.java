package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Stock transfer details.")
public record StockTransferResponse(
        @Schema(description = "Transfer ID.") UUID transferId,
        @Schema(description = "Human-readable transfer reference.") String transferReference,
        @Schema(description = "Catalog product ID.") UUID catalogProductId,
        @Schema(description = "Variant key.") String variantKey,
        @Schema(description = "Source warehouse ID.") UUID fromWarehouseId,
        @Schema(description = "Destination warehouse ID.") UUID toWarehouseId,
        @Schema(description = "Transferred quantity.") int quantity,
        @Schema(description = "Creation time.") Instant createdAt
) {
}
