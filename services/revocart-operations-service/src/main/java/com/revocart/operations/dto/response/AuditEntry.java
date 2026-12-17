package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record AuditEntry(UUID id, String action, UUID actorId, String actorRole,
                             String details, Instant createdAt) {
    }
