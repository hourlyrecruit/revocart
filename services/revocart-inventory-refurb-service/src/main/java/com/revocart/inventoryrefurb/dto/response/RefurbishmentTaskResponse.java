package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;
import java.util.UUID;

public record RefurbishmentTaskResponse(
        UUID id,
        String taskType,
        String status,
        UUID assignedTo,
        String notes,
        Instant startedAt,
        Instant completedAt,
        UUID completedBy
) {
}
