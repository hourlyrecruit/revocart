package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.Map;

@Schema(description = "Inventory statistics.")
public record InventoryStatsResponse(
        @Schema(description = "Total devices.") long totalDevices,
        @Schema(description = "Available devices.") long availableDevices,
        @Schema(description = "Devices with intake pending.") long intakePendingDevices,
        @Schema(description = "Devices in refurbishment.") long inRefurbishmentDevices,
        @Schema(description = "Devices waiting for quality approval.") long qualityApprovalDevices,
        @Schema(description = "Reserved devices.") long reservedDevices,
        @Schema(description = "Sold devices.") long soldDevices,
        @Schema(description = "Scrapped devices.") long scrappedDevices,
        @Schema(description = "Devices from supplier stock.") long supplierStockDevices,
        @Schema(description = "Devices acquired from customers.") long acquiredDevices,
        @Schema(description = "Acquisition cost value of available devices.") BigDecimal availableInventoryCostValue,
        @Schema(description = "Acquisition cost value of acquired devices.") BigDecimal acquiredInventoryCostValue,
        @Schema(description = "Quantity stock on hand.") long quantityStockOnHand,
        @Schema(description = "Quantity stock reserved.") long quantityStockReserved,
        @Schema(description = "Quantity stock available.") long quantityStockAvailable,
        @Schema(description = "Number of low-stock items.") long lowStockItemCount,
        @Schema(description = "Device count by status.") Map<String, Long> statusCounts
) {
}
