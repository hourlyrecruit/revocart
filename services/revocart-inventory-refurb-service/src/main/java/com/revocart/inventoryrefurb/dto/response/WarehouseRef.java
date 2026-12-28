package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Warehouse reference.")
public record WarehouseRef(
        @Schema(description = "Warehouse ID.") UUID id,
        @Schema(description = "Warehouse code.") String code,
        @Schema(description = "Warehouse name.") String name) {
}
