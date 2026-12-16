package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SupplierReceiptResponse(
        UUID id,
        String receiptReference,
        String supplierName,
        String invoiceReference,
        UUID warehouseId,
        int totalUnits,
        List<UUID> deviceIds,
        Instant createdAt
) {
}
