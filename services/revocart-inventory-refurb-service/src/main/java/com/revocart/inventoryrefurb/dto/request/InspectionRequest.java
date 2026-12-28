package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request to record a device inspection result.")
public record InspectionRequest(
        @Schema(description = "Inspection result.") @NotBlank(message = "Inspection result is required") String inspectionResult,
        @Schema(description = "Inspection findings.") String inspectionFindings,
        @Schema(description = "Condition grade.") String conditionGrade,
        @Schema(description = "True if refurbishment is required.") Boolean requiresRefurbishment) {
}
