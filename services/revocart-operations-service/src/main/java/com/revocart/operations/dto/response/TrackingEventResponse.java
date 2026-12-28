package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Shipment tracking event details.")
public record TrackingEventResponse(
        @Schema(description = "Tracking event ID.") UUID id,
        @Schema(description = "Shipment ID.") UUID shipmentId,
        @Schema(description = "Courier code.") String courierCode,
        @Schema(description = "Tracking number.") String trackingNumber,
        @Schema(description = "Tracking status.") String status,
        @Schema(description = "Current location.") String location,
        @Schema(description = "Tracking remarks.") String remarks,
        @Schema(description = "Event source.") String source,
        @Schema(description = "Event time.") Instant eventTime,
        @Schema(description = "User ID that recorded the event.") UUID recordedBy,
        @Schema(description = "Tracking URL.") String trackingUrl) {
}
