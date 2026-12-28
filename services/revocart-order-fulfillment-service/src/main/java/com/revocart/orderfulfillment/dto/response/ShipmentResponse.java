package com.revocart.orderfulfillment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Shipment details.")
public record ShipmentResponse(
        @Schema(description = "Shipment ID.") UUID id,
        @Schema(description = "Human-readable shipment reference.") String shipmentReference,
        @Schema(description = "Order ID.") UUID orderId,
        @Schema(description = "Store ID that fulfills the shipment.") UUID storeId,
        @Schema(description = "Fulfillment type.") String fulfillmentType,
        @Schema(description = "Shipment status.") String status,
        @Schema(description = "Courier provider name.") String courierProvider,
        @Schema(description = "Tracking number.") String trackingNumber,
        @Schema(description = "Shipping fee.") BigDecimal shippingFee,
        @Schema(description = "Shipping subsidy amount.") BigDecimal subsidyAmount,
        @Schema(description = "Tracking URL.") String trackingUrl,
        @Schema(description = "Manual tracking note.") String manualTrackingNote,
        @Schema(description = "Shipped time, if shipped.") Instant shippedAt,
        @Schema(description = "Delivered time, if delivered.") Instant deliveredAt,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt,
        @Schema(description = "Shipped items.") List<Map<String, Object>> items) {
}
