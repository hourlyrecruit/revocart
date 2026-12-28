package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to update a status with notes.")
public record StatusUpdateRequest(
        @Schema(description = "New status.") String status,
        @Schema(description = "Optional status note.") String note,
        @Schema(description = "Message shown to the customer.") String customerVisibleMessage,
        @Schema(description = "Internal note.") String internalNote) {
}
