package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Purchase order receipt details.")
public record ReceiptResponse(
        @Schema(description = "Receipt ID.") UUID id,
        @Schema(description = "Human-readable receipt reference.") String receiptReference,
        @Schema(description = "Purchase order ID.") UUID purchaseOrderId,
        @Schema(description = "Idempotency key.") String idempotencyKey,
        @Schema(description = "Receipt status.") String status,
        @Schema(description = "Failure reason, if failed.") String failureReason,
        @Schema(description = "User ID that received the items.") UUID receivedBy,
        @Schema(description = "Receipt time.") Instant receivedAt,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "Received items.") List<Map<String, Object>> items) {
}
