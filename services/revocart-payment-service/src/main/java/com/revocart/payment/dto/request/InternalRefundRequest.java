package com.revocart.payment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Internal request to create a refund.")
public record InternalRefundRequest(
        @Schema(description = "Payment ID to refund.") UUID paymentId,
        @Schema(description = "Order ID for the payment.") UUID orderId,
        @Schema(description = "Refund amount. Must be greater than zero.") BigDecimal amount,
        @Schema(description = "Refund reason.") String reason,
        @Schema(description = "Optional idempotency key to prevent duplicate refunds.") String idempotencyKey,
        @Schema(description = "User ID that requested the refund.") UUID actorId) {
}
