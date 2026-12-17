package com.revocart.reporting.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Standard RevoCart Kafka event envelope (docs/architecture/03). */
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
