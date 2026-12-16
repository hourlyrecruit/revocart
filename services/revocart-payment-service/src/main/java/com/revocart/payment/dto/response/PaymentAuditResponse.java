package com.revocart.payment.dto.response;

import java.time.Instant;
import java.util.UUID;

public record PaymentAuditResponse(UUID id, UUID paymentId, UUID refundId, String action, UUID actorId,
                                   String details, Instant createdAt) {
}
