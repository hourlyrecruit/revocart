package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReservationResponse(
        UUID id,
        String reservationReference,
        String referenceType,
        UUID referenceId,
        UUID customerId,
        String status,
        Instant expiresAt,
        Instant committedAt,
        Instant releasedAt,
        String releaseReason,
        List<ReservationItemResponse> items,
        Instant createdAt,
        Instant updatedAt
) {
}
