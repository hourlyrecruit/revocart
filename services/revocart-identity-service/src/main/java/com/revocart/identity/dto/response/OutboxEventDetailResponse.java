package com.revocart.identity.dto.response;

import java.time.Instant;
import java.util.UUID;

public record OutboxEventDetailResponse(
        UUID eventId,
        String aggregateId,
        String eventType,
        String topic,
        String payload,
        String status,
        int retryCount,
        Instant createdAt,
        Instant failedAt,
        Instant publishedAt,
        Instant nextRetryAt,
        String lastError
) {
}