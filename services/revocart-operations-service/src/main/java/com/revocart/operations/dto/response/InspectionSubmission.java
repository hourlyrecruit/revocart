package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Submitted inspection details.")
public record InspectionSubmission(
        @Schema(description = "Checklist ID.") UUID checklistId,
        @Schema(description = "Inspection outcome.") String outcome,
        @Schema(description = "Inspection findings.") String findings,
        @Schema(description = "Checklist responses.") Map<String, Object> responses) {
}
