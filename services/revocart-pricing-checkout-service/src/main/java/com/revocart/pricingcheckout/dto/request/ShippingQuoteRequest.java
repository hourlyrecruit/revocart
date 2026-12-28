package com.revocart.pricingcheckout.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Request for a shipping quote.")
public record ShippingQuoteRequest(
        @Schema(description = "Postal code.") String pincode,
        @Schema(description = "City.") String city,
        @Schema(description = "State.") String state,
        @Schema(description = "Order subtotal.") BigDecimal subtotal) {
}
