package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request to record a quality check.")
public record QualityCheckRequest(
        @Schema(description = "Check type.") @NotBlank(message = "Check type is required") String checkType,
        @Schema(description = "Quality check result.") @NotBlank(message = "Quality check result is required") String result,
        @Schema(description = "Optional notes.") String notes
) {
}
