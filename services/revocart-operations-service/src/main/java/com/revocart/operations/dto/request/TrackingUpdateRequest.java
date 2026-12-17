package com.revocart.operations.dto.request;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TrackingUpdateRequest(UUID shipmentId, String courierCode, String trackingNumber, String status,
                                        String location, String remarks, OffsetDateTime eventTime) {
    }
