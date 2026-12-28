package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Reservation item details.")
public record ReservationItemResponse(
        @Schema(description = "Reservation item ID.") UUID id,
        @Schema(description = "Reservation line type.") String lineType,
        @Schema(description = "Catalog product ID.") UUID catalogProductId,
        @Schema(description = "Inventory device ID.") UUID inventoryDeviceId,
        @Schema(description = "Stock item ID.") UUID stockItemId,
        @Schema(description = "Warehouse ID.") UUID warehouseId,
        @Schema(description = "Quantity.") int quantity
) {
}
