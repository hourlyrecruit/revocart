package com.revocart.payment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SellingPaymentResponse(UUID id, String paymentReference, UUID sellingRequestId,
                                     String sellingRequestReference, UUID customerId, BigDecimal amount,
                                     String currency, String method, String status, String providerReference,
                                     String failureReason, Instant createdAt, Instant completedAt) {
}
