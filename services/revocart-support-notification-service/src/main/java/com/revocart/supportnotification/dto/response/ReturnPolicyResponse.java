package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Return policy details.")
public record ReturnPolicyResponse(
        @Schema(description = "Return policy ID.")
        UUID id,
        @Schema(description = "Product category ID.")
        UUID categoryId,
        @Schema(description = "Policy version number.")
        int version,
        @Schema(description = "Policy start date.")
        LocalDate effectiveFrom,
        @Schema(description = "Policy end date, if set.")
        LocalDate effectiveTo,
        @Schema(description = "Return window in days.")
        int returnWindowDays,
        @Schema(description = "True if full-quantity returns are allowed.")
        boolean fullRefundAllowed,
        @Schema(description = "True if partial-quantity returns are allowed.")
        boolean partialRefundAllowed,
        @Schema(description = "Restocking fee percent.")
        BigDecimal restockingFeePercent,
        @Schema(description = "Return policy text.")
        String policyText,
        @Schema(description = "True when the policy is active.")
        boolean active,
        @Schema(description = "User ID that created the policy.")
        UUID createdBy,
        @Schema(description = "Creation time.")
        Instant createdAt) {
}
