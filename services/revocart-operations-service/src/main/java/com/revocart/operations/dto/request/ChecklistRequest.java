package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to create or update a checklist.")
public record ChecklistRequest(
        @Schema(description = "Category ID.") UUID categoryId,
        @Schema(description = "Checklist name.") String name,
        @Schema(description = "Checklist items.") List<ChecklistItemRequest> items) {
}
