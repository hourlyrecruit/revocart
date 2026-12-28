package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;

@Schema(description = "Request to configure inventory settings for a product.")
public record ProductConfigRequest(
        @Schema(description = "Inventory model.") String inventoryModel,
        @Schema(description = "Low-stock threshold. Must not be negative.") @Min(value = 0, message = "Low-stock threshold cannot be negative") Integer lowStockThreshold
) {
}
