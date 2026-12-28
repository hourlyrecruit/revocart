package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Product inventory configuration.")
public record ProductConfigResponse(
        @Schema(description = "Catalog product ID.") UUID catalogProductId,
        @Schema(description = "Inventory model.") String inventoryModel,
        @Schema(description = "Low-stock threshold.") int lowStockThreshold,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt
) {
}
