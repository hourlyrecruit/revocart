package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to mark a pickup as collected.")
public record CollectRequest(
        @Schema(description = "Receipt reference.") String receiptReference,
        @Schema(description = "Optional notes.") String notes) {
}
