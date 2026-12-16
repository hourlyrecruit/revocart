package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;
import java.util.UUID;

public record StockTransferResponse(
        UUID transferId,
        String transferReference,
        UUID catalogProductId,
        String variantKey,
        UUID fromWarehouseId,
        UUID toWarehouseId,
        int quantity,
        Instant createdAt
) {
}
