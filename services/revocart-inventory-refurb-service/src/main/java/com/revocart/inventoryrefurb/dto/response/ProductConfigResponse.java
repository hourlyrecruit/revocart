package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ProductConfigResponse(
        UUID catalogProductId,
        String inventoryModel,
        int lowStockThreshold,
        Instant createdAt,
        Instant updatedAt
) {
}
