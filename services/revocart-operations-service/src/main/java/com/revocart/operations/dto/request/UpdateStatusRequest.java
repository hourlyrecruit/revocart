package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to update a status.")
public record UpdateStatusRequest(
        @Schema(description = "New status.") String status,
        @Schema(description = "Reason for the status change.") String reason) {
}
