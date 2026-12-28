package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to create or update a content section.")
public record SectionRequest(
        @Schema(description = "Section key.") String sectionKey,
        @Schema(description = "Section title.") String title,
        @Schema(description = "Section type.") String sectionType,
        @Schema(description = "Display order.") Integer displayOrder,
        @Schema(description = "Optional start time in ISO-8601 format.") String startsAt,
        @Schema(description = "Optional end time in ISO-8601 format.") String endsAt) {
}
