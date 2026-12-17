package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ReceiptResponse(UUID id, String receiptReference, UUID purchaseOrderId, String idempotencyKey,
                                  String status, String failureReason, UUID receivedBy, Instant receivedAt,
                                  String notes, List<Map<String, Object>> items) {
    }
