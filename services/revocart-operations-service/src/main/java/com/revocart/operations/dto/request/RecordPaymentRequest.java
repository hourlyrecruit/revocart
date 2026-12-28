package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to record a payment result.")
public record RecordPaymentRequest(
        @Schema(description = "Payment outcome.") String outcome,
        @Schema(description = "Payment method.") String method,
        @Schema(description = "Payment reference.") String reference,
        @Schema(description = "Failure reason, if the payment failed.") String failureReason) {
}
