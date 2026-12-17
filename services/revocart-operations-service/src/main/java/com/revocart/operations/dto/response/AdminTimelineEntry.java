package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record AdminTimelineEntry(UUID id, String fromStatus, String toStatus, String description,
                                     String internalNote, UUID actorId, String actorRole,
                                     Instant occurredAt) {
    }
