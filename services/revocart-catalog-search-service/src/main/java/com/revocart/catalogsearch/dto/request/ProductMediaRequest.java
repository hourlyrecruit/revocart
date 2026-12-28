package com.revocart.catalogsearch.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to add media to a product.")
public record ProductMediaRequest(
        @Schema(description = "Optional variant ID.") UUID variantId,
        @Schema(description = "Media URL.") String url,
        @Schema(description = "Media type, such as IMAGE.") String mediaType,
        @Schema(description = "Optional alt text.") String altText,
        @Schema(description = "Optional display order.") Integer displayOrder,
        @Schema(description = "True to mark the media as the primary image.") Boolean primaryMedia) {
}
