package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Warehouse details.")
public record WarehouseResponse(
        @Schema(description = "Warehouse ID.") UUID id,
        @Schema(description = "Warehouse code.") String code,
        @Schema(description = "Warehouse name.") String name,
        @Schema(description = "Warehouse address.") String address,
        @Schema(description = "True when the warehouse is active.") boolean active,
        @Schema(description = "Location type.") String locationType,
        @Schema(description = "Store ID, if the warehouse is linked to a store.") UUID storeId,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt
) {
}
