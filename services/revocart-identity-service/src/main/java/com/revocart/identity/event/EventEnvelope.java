package com.revocart.identity.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Standard RevoCart Kafka event envelope (Section 7.3).
 * Payloads must contain only entity identifiers and minimal safe business facts (never PII/secrets).
 */
public record EventEnvelope(
        UUID eventId,
        String eventType,
        String eventVersion,
        Instant occurredAt,
        String producer,
        String correlationId,
        String aggregateId,
        String traceId,
        Map<String, Object> payload
) {
}
