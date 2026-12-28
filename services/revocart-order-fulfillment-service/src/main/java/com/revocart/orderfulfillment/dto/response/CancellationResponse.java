package com.revocart.orderfulfillment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Order cancellation details.")
public record CancellationResponse(
        @Schema(description = "Cancellation ID.") UUID id,
        @Schema(description = "Human-readable cancellation reference.") String cancellationReference,
        @Schema(description = "Order ID.") UUID orderId,
        @Schema(description = "Cancellation type.") String cancellationType,
        @Schema(description = "Cancellation reason.") String reason,
        @Schema(description = "Refund amount.") BigDecimal refundAmount,
        @Schema(description = "Cancellation status.") String status,
        @Schema(description = "User ID that created the cancellation.") UUID createdBy,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Cancelled items.") List<Map<String, Object>> items) {
}
