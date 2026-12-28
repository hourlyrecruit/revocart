package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Section item to configure.")
public record SectionItemRequest(
        @Schema(description = "Product ID.") UUID productId,
        @Schema(description = "Category ID.") UUID categoryId,
        @Schema(description = "Banner ID.") UUID bannerId,
        @Schema(description = "Campaign ID.") UUID campaignId,
        @Schema(description = "Media ID.") UUID mediaId,
        @Schema(description = "Display order.") Integer displayOrder) {
}
