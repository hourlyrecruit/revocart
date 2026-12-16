package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;
import java.util.UUID;

public record MovementResponse(
        UUID id,
        String movementType,
        String fromStatus,
        String toStatus,
        UUID fromWarehouseId,
        UUID toWarehouseId,
        String referenceType,
        UUID referenceId,
        String details,
        UUID actorId,
        String actorRole,
        Instant createdAt
) {
}
