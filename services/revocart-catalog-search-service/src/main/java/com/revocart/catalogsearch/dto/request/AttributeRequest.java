package com.revocart.catalogsearch.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to create or update a product attribute.")
public record AttributeRequest(
        @Schema(description = "Attribute name.") String name,
        @Schema(description = "Attribute slug used in filters.") String slug,
        @Schema(description = "Attribute data type, such as STRING or NUMBER.") String dataType,
        @Schema(description = "Optional unit of measure.") String unit,
        @Schema(description = "True if the attribute can be used as a filter.") Boolean filterable,
        @Schema(description = "Optional display order.") Integer displayOrder) {
}
