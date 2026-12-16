
package com.revocart.catalogsearch.event.dto;

import com.revocart.catalogsearch.entity.ProductType;

import java.time.Instant;
import java.util.UUID;

public record ProductUpdatedEvent(
        UUID eventId,
        UUID productId,
        UUID modelId,
        String sku,
        String title,
        ProductType productType,
        String refurbishmentGrade,
        String description,
        Instant occurredAt
) {
}
