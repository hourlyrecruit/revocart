package com.revocart.catalogsearch.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Product variant details.")
public record VariantResponse(
        @Schema(description = "Variant ID.") UUID id,
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Variant SKU.") String sku,
        @Schema(description = "Variant name.") String name,
        @Schema(description = "Variant price override, if set.") BigDecimal priceOverride,
        @Schema(description = "Variant attributes.") Map<String, Object> attributes,
        @Schema(description = "Variant image URL.") String imageUrl,
        @Schema(description = "Variant status.") String status,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
