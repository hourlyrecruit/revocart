package com.revocart.payment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Refund details.")
public record RefundResponse(
        @Schema(description = "Refund ID.") UUID id,
        @Schema(description = "Human-readable refund reference.") String refundReference,
        @Schema(description = "Payment ID.") UUID paymentId,
        @Schema(description = "Order ID.") UUID orderId,
        @Schema(description = "User ID.") UUID userId,
        @Schema(description = "Refund amount.") BigDecimal amount,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Refund reason.") String reason,
        @Schema(description = "Refund status.") String status,
        @Schema(description = "Payment gateway refund ID, if set.") String gatewayRefundId,
        @Schema(description = "Failure reason, if any.") String failureReason,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Completion time, if completed.") Instant completedAt) {
}
