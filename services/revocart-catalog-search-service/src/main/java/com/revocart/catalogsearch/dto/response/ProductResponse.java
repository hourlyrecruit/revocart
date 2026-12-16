package com.revocart.catalogsearch.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProductResponse(
        UUID id,
        String sku,
        String name,
        String brand,
        String category,
        String description,
        String productType,
        BigDecimal price,
        String currency,
        String imageUrl,
        String specs,
        String status,
        boolean featured,
        Instant createdAt,
        Instant updatedAt
) {
}
