package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Request to resolve a warranty claim.")
public record ResolutionRequest(
        @Schema(description = "Claim resolution: REPAIR, REPLACEMENT, REFUND or REJECTION.")
        String resolution,
        @Schema(description = "Optional resolution notes.")
        String resolutionNotes,
        @Schema(description = "True if a rejected claim needs an additional charge.")
        Boolean additionalChargeRequired,
        @Schema(description = "Additional charge amount. Cannot be negative.")
        BigDecimal additionalChargeAmount,
        @Schema(description = "Refund amount for a REFUND resolution. Cannot be negative.")
        BigDecimal refundAmount) {
}
