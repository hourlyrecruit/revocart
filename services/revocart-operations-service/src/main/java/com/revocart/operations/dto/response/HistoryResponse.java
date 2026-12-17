package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record HistoryResponse(UUID id, String event, Instant previousStart, Instant newStart,
                                  UUID previousStoreId, UUID newStoreId, String reason,
                                  UUID actorId, String actorRole, Instant occurredAt) {
    }
