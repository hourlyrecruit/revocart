
package com.revocart.catalogsearch.event.dto;

import java.time.Instant;
import java.util.UUID;

public record ProductUnpublishedEvent(
        UUID eventId,
        UUID productId,
        String sku,
        String reason,
        Instant occurredAt
) {
}
