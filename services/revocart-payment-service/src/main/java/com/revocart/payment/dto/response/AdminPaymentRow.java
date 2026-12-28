package com.revocart.payment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Admin payment or refund row.")
public record AdminPaymentRow(
        @Schema(description = "Payment or refund ID.") UUID id,
        @Schema(description = "Record type: PAYMENT or REFUND.") String type,
        @Schema(description = "Human-readable payment or refund reference.") String paymentReference,
        @Schema(description = "User ID.") UUID userId,
        @Schema(description = "Order ID, selling request ID, or payment ID for the row.") UUID relatedId,
        @Schema(description = "Human-readable reference for the related record.") String relatedReference,
        @Schema(description = "Amount.") BigDecimal amount,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Payment method code.") String method,
        @Schema(description = "Payment or refund status.") String status,
        @Schema(description = "Provider reference, if set.") String providerReference,
        @Schema(description = "Failure reason, if any.") String failureReason,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Completion time, if completed.") Instant completedAt) {
}
