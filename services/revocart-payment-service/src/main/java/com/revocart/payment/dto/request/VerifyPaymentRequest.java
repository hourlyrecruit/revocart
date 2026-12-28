package com.revocart.payment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to verify a Razorpay payment.")
public record VerifyPaymentRequest(
        @Schema(description = "Razorpay order ID.") String razorpayOrderId,
        @Schema(description = "Razorpay payment ID.") String razorpayPaymentId,
        @Schema(description = "Razorpay signature to verify.") String razorpaySignature) {
}
