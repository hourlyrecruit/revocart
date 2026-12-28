package com.revocart.pricingcheckout.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to save GST registration details.")
public record GstRegistrationRequest(
        @Schema(description = "Legal business name.") String legalBusinessName,
        @Schema(description = "Business address.") String businessAddress,
        @Schema(description = "GST identification number.") String gstin,
        @Schema(description = "Business state.") String state,
        @Schema(description = "State code.") String stateCode,
        @Schema(description = "Invoice number series prefix.") String invoiceSeriesPrefix) {
}
