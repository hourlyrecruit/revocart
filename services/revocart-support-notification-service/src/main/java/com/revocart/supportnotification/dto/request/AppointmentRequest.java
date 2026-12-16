package com.revocart.supportnotification.dto.request;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AppointmentRequest(String mode, OffsetDateTime scheduledAt, UUID storeId, String pickupAddress,
                                 String notes) {
}
