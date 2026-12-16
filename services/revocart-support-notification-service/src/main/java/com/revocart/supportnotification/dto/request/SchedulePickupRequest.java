package com.revocart.supportnotification.dto.request;

import java.time.OffsetDateTime;

public record SchedulePickupRequest(OffsetDateTime pickupScheduledAt, String pickupAddress) {
}
