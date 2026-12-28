package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Warranty claim details.")
public record ClaimDetail(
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
        @Schema(description = "Resolution notes.")
        String resolutionNotes,
        @Schema(description = "Inspection outcome, if recorded.")
        String inspectionOutcome,
        @Schema(description = "Inspection notes.")
        String inspectionNotes,
        @Schema(description = "True when an additional charge is required.")
        boolean additionalChargeRequired,
        @Schema(description = "Additional charge amount.")
        BigDecimal additionalChargeAmount,
        @Schema(description = "Additional charge status.")
        String additionalChargeStatus,
        @Schema(description = "Refund amount.")
        BigDecimal refundAmount,
        @Schema(description = "Recorded warranty cost.")
        BigDecimal costAmount,
        @Schema(description = "Cost notes.")
        String costNotes,
        @Schema(description = "Creation time.")
        Instant createdAt,
        @Schema(description = "Last update time.")
        Instant updatedAt,
        @Schema(description = "Close time, if closed.")
        Instant closedAt,
        @Schema(description = "Claim event history.")
        List<Map<String, Object>> events,
        @Schema(description = "Scheduled appointments for the claim.")
        List<Map<String, Object>> appointments) {
}
