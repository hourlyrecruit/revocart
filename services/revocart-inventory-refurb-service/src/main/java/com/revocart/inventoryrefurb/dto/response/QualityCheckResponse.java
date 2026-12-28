package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Quality check details.")
public record QualityCheckResponse(
        @Schema(description = "Quality check ID.") UUID id,
        @Schema(description = "Check type.") String checkType,
        @Schema(description = "Quality check result.") String result,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "User ID that checked.") UUID checkedBy,
        @Schema(description = "Check time.") Instant checkedAt
) {
}
