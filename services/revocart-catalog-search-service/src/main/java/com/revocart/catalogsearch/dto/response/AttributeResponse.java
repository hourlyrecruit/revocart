package com.revocart.catalogsearch.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Product attribute details.")
public record AttributeResponse(
        @Schema(description = "Attribute ID.") UUID id,
        @Schema(description = "Attribute name.") String name,
        @Schema(description = "Attribute slug used in filters.") String slug,
        @Schema(description = "Attribute data type.") String dataType,
        @Schema(description = "Unit of measure.") String unit,
        @Schema(description = "True if the attribute can be used as a filter.") boolean filterable,
        @Schema(description = "Display order.") int displayOrder,
        @Schema(description = "True when the attribute is active.") boolean active) {
}
