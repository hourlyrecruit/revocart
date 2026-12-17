package com.revocart.operations.dto.request;

import java.time.Instant;
import java.util.UUID;

public record ScheduleRequest(Instant scheduledStart, Instant scheduledEnd, UUID storeId,
                                  String notes) {
    }
