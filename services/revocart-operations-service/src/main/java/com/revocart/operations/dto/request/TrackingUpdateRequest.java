package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "Request to add a shipment tracking update.")
public record TrackingUpdateRequest(
        @Schema(description = "Shipment ID.") UUID shipmentId,
        @Schema(description = "Courier code.") String courierCode,
        @Schema(description = "Tracking number.") String trackingNumber,
        @Schema(description = "Tracking status.") String status,
        @Schema(description = "Current location.") String location,
        @Schema(description = "Tracking remarks.") String remarks,
        @Schema(description = "Event time.") OffsetDateTime eventTime) {
}
