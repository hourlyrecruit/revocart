package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Inspection record.")
public record InspectionResponse(
        @Schema(description = "Inspection ID.")
        UUID id,
        @Schema(description = "Inspector user ID.")
        UUID inspectorId,
        @Schema(description = "Inspection outcome.")
        String outcome,
        @Schema(description = "Inspection notes.")
        String notes,
        @Schema(description = "Inspection time.")
        Instant inspectedAt) {
}
