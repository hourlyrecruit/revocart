package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Warranty policy details.")
public record PolicyResponse(
        @Schema(description = "Warranty policy ID.")
        UUID id,
        @Schema(description = "Product category ID.")
        UUID categoryId,
        @Schema(description = "Policy version number.")
        int version,
        @Schema(description = "Policy start date.")
        LocalDate effectiveFrom,
        @Schema(description = "Policy end date, if set.")
        LocalDate effectiveTo,
        @Schema(description = "Warranty duration in months.")
        int warrantyMonths,
        @Schema(description = "Warranty policy text.")
        String policyText,
        @Schema(description = "True when the policy is active.")
        boolean active,
        @Schema(description = "User ID that created the policy.")
        UUID createdBy,
        @Schema(description = "Creation time.")
        Instant createdAt) {
}
