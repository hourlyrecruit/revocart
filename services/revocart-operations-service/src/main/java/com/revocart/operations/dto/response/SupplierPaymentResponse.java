package com.revocart.operations.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SupplierPaymentResponse(UUID id, String paymentReference, UUID supplierId, UUID purchaseOrderId,
                                          BigDecimal amount, String currency, String method,
                                          String providerReference, String status, Instant paidAt,
                                          UUID reconciledBy, Instant reconciledAt, String notes,
                                          Instant createdAt) {
    }
