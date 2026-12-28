package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Checklist details.")
public record ChecklistResponse(
        @Schema(description = "Checklist ID.") UUID id,
        @Schema(description = "Category ID.") UUID categoryId,
        @Schema(description = "Checklist version.") int version,
        @Schema(description = "Checklist name.") String name,
        @Schema(description = "True when the checklist is active.") boolean active,
        @Schema(description = "User ID that created the checklist.") UUID createdBy,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Checklist items.") List<ChecklistItemResponse> items) {
}
