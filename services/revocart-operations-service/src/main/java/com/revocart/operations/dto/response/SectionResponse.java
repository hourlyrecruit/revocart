package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Content section details.")
public record SectionResponse(
        @Schema(description = "Section ID.") UUID id,
        @Schema(description = "Section key.") String sectionKey,
        @Schema(description = "Section title.") String title,
        @Schema(description = "Section type.") String sectionType,
        @Schema(description = "Display order.") int displayOrder,
        @Schema(description = "Start time, if set.") Instant startsAt,
        @Schema(description = "End time, if set.") Instant endsAt,
        @Schema(description = "True when the section is active.") boolean active,
        @Schema(description = "User ID that created the section.") UUID createdBy,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt,
        @Schema(description = "Section items.") List<SectionItemResponse> items) {
}
