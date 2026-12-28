package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Section item details.")
public record SectionItemResponse(
        @Schema(description = "Section item ID.") UUID id,
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Category ID.") UUID categoryId,
        @Schema(description = "Banner ID.") UUID bannerId,
        @Schema(description = "Campaign ID.") UUID campaignId,
        @Schema(description = "Media ID.") UUID mediaId,
        @Schema(description = "Display order.") int displayOrder,
        @Schema(description = "True when the item is active.") boolean active) {
}
