package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to start an inspection.")
public record StartInspectionRequest(
        @Schema(description = "Optional notes.") String notes) {
}
