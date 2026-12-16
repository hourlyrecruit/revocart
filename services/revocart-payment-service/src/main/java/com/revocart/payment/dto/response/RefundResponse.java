package com.revocart.payment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RefundResponse(UUID id, String refundReference, UUID paymentId, UUID orderId, UUID userId,
                             BigDecimal amount, String currency, String reason, String status,
                             String gatewayRefundId, String failureReason, Instant createdAt,
                             Instant completedAt) {
}
