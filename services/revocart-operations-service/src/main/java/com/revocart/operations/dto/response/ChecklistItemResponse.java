package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "Checklist item details.")
public record ChecklistItemResponse(
        @Schema(description = "Checklist item ID.") UUID id,
        @Schema(description = "Item key.") String itemKey,
        @Schema(description = "Item label.") String label,
        @Schema(description = "Item description.") String description,
        @Schema(description = "Response type.") String responseType,
        @Schema(description = "Answer options.") List<String> options,
        @Schema(description = "True if the item is required.") boolean required,
        @Schema(description = "Display order.") int displayOrder) {
}
