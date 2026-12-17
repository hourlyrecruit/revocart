package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.HistoryResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AppointmentResponse(UUID id, UUID sellingRequestId, String sellingRequestReference,
                                      UUID customerId, String customerName, String customerPhone,
                                      UUID storeId, String storeName, String storeCity, String storeAddress,
                                      String storePhone, String visitType, String status,
                                      Instant scheduledStart, Instant scheduledEnd,
                                      String addressLine1, String addressLine2, String city, String state,
                                      String pincode, String notes, int rescheduleCount,
                                      String cancellationReason, Instant createdAt, Instant updatedAt,
                                      List<HistoryResponse> history) {
    }
