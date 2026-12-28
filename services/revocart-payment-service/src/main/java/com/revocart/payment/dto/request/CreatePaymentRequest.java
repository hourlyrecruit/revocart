package com.revocart.payment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to create a payment for an order.")
public record CreatePaymentRequest(
        @Schema(description = "Order ID to pay for.") UUID orderId,
        @Schema(description = "Payment method code.") String method) {
}
