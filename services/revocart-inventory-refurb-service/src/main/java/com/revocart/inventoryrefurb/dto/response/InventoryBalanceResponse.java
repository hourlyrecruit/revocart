package com.revocart.inventoryrefurb.dto.response;

import com.revocart.inventoryrefurb.entity.ProductCondition;

import java.time.Instant;

public record InventoryBalanceResponse(

        Long id,
        Long productId,
        String sku,
        Long locationId,
        ProductCondition productCondition,
        Integer quantityOnHand,
        Integer quantityReserved,
        Integer availableQuantity,
        Long version,
        Instant createdAt,
        Instant updatedAt

) {
}