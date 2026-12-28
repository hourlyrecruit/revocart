package com.revocart.payment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Payment audit entry.")
public record PaymentAuditResponse(
        @Schema(description = "Audit entry ID.") UUID id,
        @Schema(description = "Payment ID, if related.") UUID paymentId,
        @Schema(description = "Refund ID, if related.") UUID refundId,
        @Schema(description = "Audit action.") String action,
        @Schema(description = "User ID that performed the action.") UUID actorId,
        @Schema(description = "Audit details.") String details,
        @Schema(description = "Creation time.") Instant createdAt) {
}
