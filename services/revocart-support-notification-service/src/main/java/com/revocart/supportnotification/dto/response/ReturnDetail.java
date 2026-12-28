package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Return request details.")
public record ReturnDetail(
        @Schema(description = "Return request ID.")
        UUID id,
        @Schema(description = "Human-readable return reference.")
        String returnReference,
        @Schema(description = "Order ID.")
        UUID orderId,
        @Schema(description = "Order number.")
        String orderNumber,
        @Schema(description = "Buyer user ID.")
        UUID userId,
        @Schema(description = "Current return status.")
        String status,
        @Schema(description = "Return method: STORE_HANDOVER or HOME_PICKUP.")
        String returnMethod,
        @Schema(description = "Pickup address, if set.")
        String pickupAddress,
        @Schema(description = "Scheduled pickup time, if set.")
        Instant pickupScheduledAt,
        @Schema(description = "Reason for the return.")
        String reason,
        @Schema(description = "Return policy ID.")
        UUID policyId,
        @Schema(description = "Return policy version.")
        Integer policyVersion,
        @Schema(description = "Creation time.")
        Instant createdAt,
        @Schema(description = "Last update time.")
        Instant updatedAt,
        @Schema(description = "Returned items.")
        List<ReturnItemResponse> items,
        @Schema(description = "Inspection records.")
        List<InspectionResponse> inspections,
        @Schema(description = "Refund details, if a refund record exists.")
        Map<String, Object> refund) {
}
