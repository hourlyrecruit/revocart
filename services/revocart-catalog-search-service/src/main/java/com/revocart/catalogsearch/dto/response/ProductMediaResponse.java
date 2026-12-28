package com.revocart.catalogsearch.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Product media details.")
public record ProductMediaResponse(
        @Schema(description = "Media ID.") UUID id,
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Variant ID, if linked.") UUID variantId,
        @Schema(description = "Media URL.") String url,
        @Schema(description = "Media type.") String mediaType,
        @Schema(description = "Alt text.") String altText,
        @Schema(description = "Display order.") int displayOrder,
        @Schema(description = "True if this is the primary media.") boolean primary) {
}
