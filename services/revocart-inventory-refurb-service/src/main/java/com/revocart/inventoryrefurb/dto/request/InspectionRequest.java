package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;

public record InspectionRequest(
        @NotBlank(message = "Inspection result is required") String inspectionResult,
        String inspectionFindings,
        String conditionGrade,
        Boolean requiresRefurbishment
) {
}
