package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;
import java.util.UUID;

public record WarehouseResponse(
        UUID id,
        String code,
        String name,
        String address,
        boolean active,
        String locationType,
        UUID storeId,
        Instant createdAt,
        Instant updatedAt
) {
}
