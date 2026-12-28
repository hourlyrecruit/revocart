package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Schema(description = "Item to reserve.")
public record ReservationItemRequest(
        @Schema(description = "Catalog product ID.") @NotNull(message = "Every reservation item requires a catalog product id") UUID catalogProductId,
        @Schema(description = "Variant key.") String variantKey,
        @Schema(description = "Reservation quantity, 1 to 10000.") @NotNull(message = "Reservation quantity is required")
        @Min(value = 1, message = "Reservation quantity must be between 1 and 10000")
        @Max(value = 10000, message = "Reservation quantity must be between 1 and 10000")
        Integer quantity,
        @Schema(description = "Warehouse ID.") UUID warehouseId
) {
}
