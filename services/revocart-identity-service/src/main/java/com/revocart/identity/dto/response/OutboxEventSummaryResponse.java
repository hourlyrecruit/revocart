package com.revocart.identity.dto.response;

import java.time.Instant;
import java.util.UUID;

public record OutboxEventSummaryResponse(
        UUID eventId,
        String aggregateId,
        String eventType,
        String topic,
        int retryCount,
        Instant createdAt,
        Instant failedAt,
        String lastError
) {
}