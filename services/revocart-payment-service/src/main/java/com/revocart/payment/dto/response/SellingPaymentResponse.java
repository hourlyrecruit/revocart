package com.revocart.payment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Selling payout payment details.")
public record SellingPaymentResponse(
        @Schema(description = "Payment ID.") UUID id,
        @Schema(description = "Human-readable payment reference.") String paymentReference,
        @Schema(description = "Selling request ID.") UUID sellingRequestId,
        @Schema(description = "Selling request reference.") String sellingRequestReference,
        @Schema(description = "Customer user ID.") UUID customerId,
        @Schema(description = "Payment amount.") BigDecimal amount,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Payment method code.") String method,
        @Schema(description = "Payment status.") String status,
        @Schema(description = "Payment provider reference.") String providerReference,
        @Schema(description = "Failure reason, if any.") String failureReason,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Completion time, if completed.") Instant completedAt) {
}
