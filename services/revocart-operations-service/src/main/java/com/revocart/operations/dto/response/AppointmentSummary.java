package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record AppointmentSummary(UUID id, UUID sellingRequestId, String sellingRequestReference,
                                     UUID customerId, String customerName, String customerPhone,
                                     String visitType, String status, UUID storeId, String storeName,
                                     String storeCity, Instant scheduledStart, Instant scheduledEnd,
                                     String city, String pincode, int rescheduleCount) {
    }
