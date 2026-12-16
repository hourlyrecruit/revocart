package com.revocart.catalogsearch.event.dto;

import java.time.Instant;
import java.util.UUID;

public record QualityCheckPassedEvent(
        UUID eventId,
        UUID productId,
        UUID qualityCheckId,
        String refurbishmentGrade,
        Instant occurredAt
) {
}
