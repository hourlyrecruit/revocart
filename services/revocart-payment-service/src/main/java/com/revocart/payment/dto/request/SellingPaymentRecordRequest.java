package com.revocart.payment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Request to record a selling payout payment.")
public record SellingPaymentRecordRequest(
        @Schema(description = "Selling request ID.") UUID sellingRequestId,
        @Schema(description = "Selling request reference.") String sellingRequestReference,
        @Schema(description = "Customer user ID.") UUID customerId,
        @Schema(description = "Payment amount.") BigDecimal amount,
        @Schema(description = "Currency code, such as INR.") String currency,
        @Schema(description = "Payment method code.") String method,
        @Schema(description = "Payment provider or transaction reference.") String reference,
        @Schema(description = "Payment outcome, such as SUCCESS or FAILED.") String outcome,
        @Schema(description = "Failure reason when the outcome is failed.") String failureReason,
        @Schema(description = "User ID that recorded the payment.") UUID recordedBy) {
}
