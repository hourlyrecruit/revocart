package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to create a purchase order.")
public record PurchaseOrderRequest(
        @Schema(description = "Supplier ID.") UUID supplierId,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Shipping amount.") BigDecimal shippingAmount,
        @Schema(description = "Expected delivery date in ISO-8601 format.") String expectedDelivery,
        @Schema(description = "Warehouse ID.") UUID warehouseId,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "Purchase order items.") List<ItemRequest> items) {
}
