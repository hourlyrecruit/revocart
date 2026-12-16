package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;
import java.util.UUID;

public record QuantityReceiptResponse(
        UUID stockItemId,
        UUID receiptId,
        String receiptReference,
        UUID warehouseId,
        int quantity,
        int onHandAfter,
        Instant createdAt
) {
}
