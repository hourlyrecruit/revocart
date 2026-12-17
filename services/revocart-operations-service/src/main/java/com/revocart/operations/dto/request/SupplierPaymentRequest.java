package com.revocart.operations.dto.request;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SupplierPaymentRequest(UUID supplierId, UUID purchaseOrderId, BigDecimal amount,
                                         String currency, String method, String providerReference,
                                         Instant paidAt, String notes) {
    }
