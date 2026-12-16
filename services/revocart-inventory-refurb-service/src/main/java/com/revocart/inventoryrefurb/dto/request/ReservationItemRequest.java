package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ReservationItemRequest(
        @NotNull(message = "Every reservation item requires a catalog product id") UUID catalogProductId,
        String variantKey,
        @NotNull(message = "Reservation quantity is required")
        @Min(value = 1, message = "Reservation quantity must be between 1 and 10000")
        @Max(value = 10000, message = "Reservation quantity must be between 1 and 10000")
        Integer quantity,
        UUID warehouseId
) {
}
