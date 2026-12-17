package com.revocart.inventoryrefurb.dto.response;

import com.revocart.inventoryrefurb.entity.StockMovementType;

import java.time.Instant;

public record InventoryMovementResponse(

        Long id,

        Long inventoryBalanceId,

        String sku,

        StockMovementType movementType,

        Integer quantityChange,

        Integer quantityBefore,

        Integer quantityAfter,

        String reason,

        String referenceId,

        Instant createdAt

) {
}
