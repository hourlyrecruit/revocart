package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "GST registration details.")
public record GstRegistrationResponse(
        @Schema(description = "GST registration ID.") UUID id,
        @Schema(description = "Legal business name.") String legalBusinessName,
        @Schema(description = "Business address.") String businessAddress,
        @Schema(description = "GST identification number.") String gstin,
        @Schema(description = "Business state.") String state,
        @Schema(description = "State code.") String stateCode,
        @Schema(description = "Invoice number series prefix.") String invoiceSeriesPrefix,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
