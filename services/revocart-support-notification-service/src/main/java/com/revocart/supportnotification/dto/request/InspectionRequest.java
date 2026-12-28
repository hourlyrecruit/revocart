package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to record an inspection outcome.")
public record InspectionRequest(
        @Schema(description = "Inspection outcome: PASSED, FAILED or NEEDS_FURTHER_REVIEW.")
        String outcome,
        @Schema(description = "Optional inspection notes.")
        String notes) {
}
