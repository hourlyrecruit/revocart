package com.revocart.payment.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record SellingPaymentRecordRequest(UUID sellingRequestId, String sellingRequestReference,
                                          UUID customerId, BigDecimal amount, String currency,
                                          String method, String reference, String outcome,
                                          String failureReason, UUID recordedBy) {
}
