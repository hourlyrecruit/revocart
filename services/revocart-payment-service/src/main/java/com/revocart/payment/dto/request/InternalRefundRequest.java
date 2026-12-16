package com.revocart.payment.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record InternalRefundRequest(UUID paymentId, UUID orderId, BigDecimal amount, String reason,
                                    String idempotencyKey, UUID actorId) {
}
