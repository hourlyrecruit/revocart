package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to update a shipment.")
public record UpdateShipmentRequest(
        @Schema(description = "Shipment status.") String status,
        @Schema(description = "Courier provider name.") String courierProvider,
        @Schema(description = "Tracking number.") String trackingNumber,
        @Schema(description = "Tracking URL.") String trackingUrl,
        @Schema(description = "Manual tracking note.") String manualTrackingNote) {
}
