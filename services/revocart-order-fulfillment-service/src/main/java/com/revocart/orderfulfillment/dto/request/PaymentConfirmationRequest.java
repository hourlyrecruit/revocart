package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to confirm payment for an order.")
public record PaymentConfirmationRequest(
        @Schema(description = "User ID that confirms the payment.") UUID actorId,
        @Schema(description = "Payment ID.") String paymentId,
        @Schema(description = "Payment reference.") String paymentReference) {
}
