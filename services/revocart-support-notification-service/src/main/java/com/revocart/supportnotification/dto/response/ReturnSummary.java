package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Return request summary.")
public record ReturnSummary(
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
        @Schema(description = "Reason for the return.")
        String reason,
        @Schema(description = "Creation time.")
        Instant createdAt,
        @Schema(description = "Last update time.")
        Instant updatedAt) {
}
