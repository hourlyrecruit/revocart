package com.revocart.payment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Purchase payment details.")
public record PurchasePaymentResponse(
        @Schema(description = "Payment ID.") UUID id,
        @Schema(description = "Human-readable payment reference.") String paymentReference,
        @Schema(description = "Order ID.") UUID orderId,
        @Schema(description = "Order number.") String orderNumber,
        @Schema(description = "Buyer user ID.") UUID userId,
        @Schema(description = "Payment amount.") BigDecimal amount,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Payment method code.") String method,
        @Schema(description = "Payment status.") String status,
        @Schema(description = "Payment gateway reference.") String gatewayReference,
        @Schema(description = "Failure reason, if any.") String failureReason,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Completion time, if completed.") Instant completedAt,
        @Schema(description = "Razorpay order ID, if created.") String gatewayOrderId,
        @Schema(description = "Razorpay payment ID, if recorded.") String gatewayPaymentId,
        @Schema(description = "Razorpay public key ID for checkout, if configured.") String razorpayKeyId) {
    public PurchasePaymentResponse(UUID id, String paymentReference, UUID orderId, String orderNumber,
                                   UUID userId, BigDecimal amount, String currency, String method,
                                   String status, String gatewayReference, String failureReason,
                                   Instant createdAt, Instant completedAt) {
        this(id, paymentReference, orderId, orderNumber, userId, amount, currency, method, status,
                gatewayReference, failureReason, createdAt, completedAt, null, null, null);
    }
}
