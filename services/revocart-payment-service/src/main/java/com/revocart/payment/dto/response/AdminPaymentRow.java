package com.revocart.payment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminPaymentRow(UUID id, String type, String paymentReference, UUID userId, UUID relatedId,
                              String relatedReference, BigDecimal amount, String currency, String method,
                              String status, String providerReference, String failureReason,
                              Instant createdAt, Instant completedAt) {
}
