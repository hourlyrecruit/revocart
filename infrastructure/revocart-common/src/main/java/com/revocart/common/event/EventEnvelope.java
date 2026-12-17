package com.revocart.common.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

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