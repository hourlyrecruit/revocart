package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ReturnDetail(UUID id, String returnReference, UUID orderId, String orderNumber, UUID userId,
                           String status, String returnMethod, String pickupAddress,
                           Instant pickupScheduledAt, String reason, UUID policyId, Integer policyVersion,
                           Instant createdAt, Instant updatedAt, List<ReturnItemResponse> items,
                           List<InspectionResponse> inspections, Map<String, Object> refund) {
}
