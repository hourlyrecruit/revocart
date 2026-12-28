package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Warranty claim summary.")
public record ClaimSummary(
        @Schema(description = "Warranty claim ID.")
        UUID id,
        @Schema(description = "Human-readable claim reference.")
        String claimReference,
        @Schema(description = "Warranty entitlement ID.")
        UUID entitlementId,
        @Schema(description = "Buyer user ID.")
        UUID userId,
        @Schema(description = "Buyer's issue description.")
        String issueDescription,
        @Schema(description = "Current claim status.")
        String status,
        @Schema(description = "Claim resolution, if set.")
        String resolution,
        @Schema(description = "Refund amount.")
        BigDecimal refundAmount,
        @Schema(description = "Recorded warranty cost.")
        BigDecimal costAmount,
        @Schema(description = "Creation time.")
        Instant createdAt,
        @Schema(description = "Last update time.")
        Instant updatedAt) {
}
