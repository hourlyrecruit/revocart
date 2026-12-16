package com.revocart.payment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PurchasePaymentResponse(UUID id, String paymentReference, UUID orderId, String orderNumber,
                                      UUID userId, BigDecimal amount, String currency, String method,
                                      String status, String gatewayReference, String failureReason,
                                      Instant createdAt, Instant completedAt,
                                      String gatewayOrderId, String gatewayPaymentId, String razorpayKeyId) {
    public PurchasePaymentResponse(UUID id, String paymentReference, UUID orderId, String orderNumber,
                                   UUID userId, BigDecimal amount, String currency, String method,
                                   String status, String gatewayReference, String failureReason,
                                   Instant createdAt, Instant completedAt) {
        this(id, paymentReference, orderId, orderNumber, userId, amount, currency, method, status,
                gatewayReference, failureReason, createdAt, completedAt, null, null, null);
    }
}
