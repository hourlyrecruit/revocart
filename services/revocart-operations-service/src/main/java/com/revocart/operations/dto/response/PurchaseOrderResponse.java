package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Schema(description = "Purchase order details.")
public record PurchaseOrderResponse(
        @Schema(description = "Purchase order ID.") UUID id,
        @Schema(description = "Purchase order number.") String poNumber,
        @Schema(description = "Supplier ID.") UUID supplierId,
        @Schema(description = "Purchase order status.") String status,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Subtotal.") BigDecimal subtotal,
        @Schema(description = "Tax amount.") BigDecimal taxAmount,
        @Schema(description = "Shipping amount.") BigDecimal shippingAmount,
        @Schema(description = "Total amount.") BigDecimal totalAmount,
        @Schema(description = "Expected delivery date.") LocalDate expectedDelivery,
        @Schema(description = "Warehouse ID.") UUID warehouseId,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "User ID that created the purchase order.") UUID createdBy,
        @Schema(description = "User ID that approved the purchase order.") UUID approvedBy,
        @Schema(description = "Approval time.") Instant approvedAt,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt,
        @Schema(description = "Purchase order items.") List<PurchaseOrderItemResponse> items) {
}
