package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Checklist item to configure.")
public record ChecklistItemRequest(
        @Schema(description = "Item key.") String itemKey,
        @Schema(description = "Item label.") String label,
        @Schema(description = "Item description.") String description,
        @Schema(description = "Response type.") String responseType,
        @Schema(description = "Answer options.") List<String> options,
        @Schema(description = "True if the item is required.") Boolean required,
        @Schema(description = "Display order.") Integer displayOrder) {
}
