package com.revocart.catalogsearch.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.Map;

@Schema(description = "Product search request.")
public record SearchRequest(
        @Schema(description = "Optional search text.") String query,
        @Schema(description = "Optional category filter.") String category,
        @Schema(description = "Optional brand filter.") String brand,
        @Schema(description = "Optional model filter.") String model,
        @Schema(description = "Optional product type filter.") String productType,
        @Schema(description = "Optional minimum price.") BigDecimal priceMin,
        @Schema(description = "Optional maximum price.") BigDecimal priceMax,
        @Schema(description = "Optional minimum discount percent.") BigDecimal discountMin,
        @Schema(description = "Optional maximum discount percent.") BigDecimal discountMax,
        @Schema(description = "Optional featured flag filter.") Boolean featured,
        @Schema(description = "Optional variant SKU filter.") String variantSku,
        @Schema(description = "Optional attribute filters as key/value pairs.") Map<String, String> attributes,
        @Schema(description = "Optional sort key.") String sort,
        @Schema(description = "Optional zero-based page index.") Integer page,
        @Schema(description = "Optional page size.") Integer size) {
}
