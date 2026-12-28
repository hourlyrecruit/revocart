package com.revocart.payment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Request to create a refund.")
public record CreateRefundRequest(
        @Schema(description = "Refund amount. Must be greater than zero.") BigDecimal amount,
        @Schema(description = "Refund reason.") String reason,
        @Schema(description = "Optional idempotency key to prevent duplicate refunds.") String idempotencyKey) {
}
