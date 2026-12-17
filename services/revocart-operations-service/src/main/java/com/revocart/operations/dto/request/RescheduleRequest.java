package com.revocart.operations.dto.request;

import java.time.Instant;
import java.util.UUID;

public record RescheduleRequest(Instant scheduledStart, Instant scheduledEnd, UUID storeId,
                                    String addressLine1, String addressLine2, String city, String state,
                                    String pincode, String notes, String reason, UUID actorId,
                                    String actorRole, String customerName, String customerPhone,
                                    String sellingRequestReference) {
    }
