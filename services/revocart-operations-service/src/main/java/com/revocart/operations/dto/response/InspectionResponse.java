package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Inspection details.")
public record InspectionResponse(
        @Schema(description = "Inspection ID.") UUID id,
        @Schema(description = "Selling request ID.") UUID sellingRequestId,
        @Schema(description = "Checklist ID.") UUID checklistId,
        @Schema(description = "Checklist version.") int checklistVersion,
        @Schema(description = "Inspection outcome.") String outcome,
        @Schema(description = "Inspection findings.") String findings,
        @Schema(description = "Checklist responses.") Map<String, Object> responses,
        @Schema(description = "User ID that inspected the device.") UUID inspectorId,
        @Schema(description = "Creation time.") Instant createdAt) {
}
