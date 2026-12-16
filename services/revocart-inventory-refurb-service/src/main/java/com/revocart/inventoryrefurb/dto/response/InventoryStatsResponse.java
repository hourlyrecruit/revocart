package com.revocart.inventoryrefurb.dto.response;

import java.math.BigDecimal;
import java.util.Map;

public record InventoryStatsResponse(
        long totalDevices,
        long availableDevices,
        long intakePendingDevices,
        long inRefurbishmentDevices,
        long qualityApprovalDevices,
        long reservedDevices,
        long soldDevices,
        long scrappedDevices,
        long supplierStockDevices,
        long acquiredDevices,
        BigDecimal availableInventoryCostValue,
        BigDecimal acquiredInventoryCostValue,
        long quantityStockOnHand,
        long quantityStockReserved,
        long quantityStockAvailable,
        long lowStockItemCount,
        Map<String, Long> statusCounts
) {
}
