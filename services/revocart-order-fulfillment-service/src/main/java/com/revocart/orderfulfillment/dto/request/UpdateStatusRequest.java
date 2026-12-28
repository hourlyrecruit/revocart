package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to update an order status.")
public record UpdateStatusRequest(
        @Schema(description = "Target order status.") String targetStatus,
        @Schema(description = "Optional status note.") String note) {
}
