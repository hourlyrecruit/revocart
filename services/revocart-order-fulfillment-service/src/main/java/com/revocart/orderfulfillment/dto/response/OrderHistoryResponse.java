package com.revocart.orderfulfillment.dto.response;

import java.time.Instant;
import java.util.UUID;

public record OrderHistoryResponse(UUID id, String fromStatus, String toStatus, UUID actorId,
                                   String actorRole, String note, Instant occurredAt) {
}
