
package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;

public record CreateInventoryReservationRequest(

        @NotNull(message = "Inventory balance ID is required")
        @Positive(message = "Inventory balance ID must be positive")
        Long inventoryBalanceId,

        @NotNull(message = "Order ID is required")
        @Positive(message = "Order ID must be positive")
        Long orderId,

        @NotNull(message = "Reservation quantity is required")
        @Positive(message = "Reservation quantity must be greater than zero")
        Integer quantity,

        Instant expiresAt

) {
}
