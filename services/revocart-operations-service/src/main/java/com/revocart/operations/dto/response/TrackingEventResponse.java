package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record TrackingEventResponse(UUID id, UUID shipmentId, String courierCode, String trackingNumber,
                                        String status, String location, String remarks, String source,
                                        Instant eventTime, UUID recordedBy, String trackingUrl) {
    }
