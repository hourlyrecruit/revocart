package com.revocart.payment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to update a refund status.")
public record UpdateRefundStatusRequest(
        @Schema(description = "New refund status.") String status,
        @Schema(description = "Failure reason for a failed refund.") String failureReason,
        @Schema(description = "Optional audit note.") String note) {
}
