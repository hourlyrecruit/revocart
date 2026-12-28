package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to approve a device for catalog listing.")
public record ApproveRequest(
        @Schema(description = "Catalog product ID.") UUID catalogProductId,
        @Schema(description = "Stock keeping unit.") String sku) {
}
