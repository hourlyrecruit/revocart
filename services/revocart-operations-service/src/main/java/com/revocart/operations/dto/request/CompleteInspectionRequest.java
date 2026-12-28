package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

@Schema(description = "Request to complete an inspection.")
public record CompleteInspectionRequest(
        @Schema(description = "Inspection result.") String result,
        @Schema(description = "Inspection findings.") String findings,
        @Schema(description = "Inspection test values.") Map<String, Object> tests,
        @Schema(description = "Photo URLs or references.") List<String> photos,
        @Schema(description = "Message shown to the customer.") String customerVisibleMessage,
        @Schema(description = "Internal notes.") String internalNotes) {
}
