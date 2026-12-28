package com.revocart.catalogsearch.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Search facet value and count.")
public record FacetResponse(
        @Schema(description = "Facet or category name.") String name,
        @Schema(description = "Number of matching products.") long productCount) {
}
