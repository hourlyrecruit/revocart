package com.revocart.catalogsearch.event.dto;

import com.revocart.catalogsearch.entity.ProductType;

import java.time.Instant;
import java.util.UUID;

public record ProductPublishedEvent(
        UUID eventId,
        UUID productId,
        UUID modelId,
        String sku,
        String title,
        ProductType productType,
        String refurbishmentGrade,
        Instant publishedAt,
        Instant occurredAt
) {
}