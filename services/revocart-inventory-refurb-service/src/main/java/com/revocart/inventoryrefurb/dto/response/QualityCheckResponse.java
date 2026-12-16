package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;
import java.util.UUID;

public record QualityCheckResponse(
        UUID id,
        String checkType,
        String result,
        String notes,
        UUID checkedBy,
        Instant checkedAt
) {
}
