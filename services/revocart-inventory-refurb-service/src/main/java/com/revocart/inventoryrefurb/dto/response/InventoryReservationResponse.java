
package com.revocart.inventoryrefurb.dto.response;

import com.revocart.inventoryrefurb.entity.ReservationStatus;

import java.time.Instant;

public record InventoryReservationResponse(

        Long id,

        Long inventoryBalanceId,

        String sku,

        Long orderId,

        Integer quantity,

        ReservationStatus status,

        Instant expiresAt,

        Instant createdAt,

        Instant updatedAt

) {
}
