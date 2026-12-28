package com.revocart.catalogsearch.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.Map;

@Schema(description = "Request to create or update a product variant.")
public record VariantRequest(
        @Schema(description = "Variant SKU.") String sku,
        @Schema(description = "Variant name.") String name,
        @Schema(description = "Optional variant price override.") BigDecimal priceOverride,
        @Schema(description = "Optional variant attributes.") Map<String, Object> attributes,
        @Schema(description = "Optional variant image URL.") String imageUrl,
        @Schema(description = "Optional variant status.") String status) {
}
