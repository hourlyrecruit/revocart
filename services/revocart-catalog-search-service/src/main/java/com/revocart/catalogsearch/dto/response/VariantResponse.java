package com.revocart.catalogsearch.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record VariantResponse(UUID id, UUID productId, String sku, String name, BigDecimal priceOverride,
                              Map<String, Object> attributes, String imageUrl, String status,
                              Instant createdAt, Instant updatedAt) {
}
