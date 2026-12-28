package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Shipping address.")
public record ShippingAddress(
        @Schema(description = "Recipient full name.") String fullName,
        @Schema(description = "Recipient phone number.") String phone,
        @Schema(description = "Address line 1.") String line1,
        @Schema(description = "Address line 2.") String line2,
        @Schema(description = "City.") String city,
        @Schema(description = "State.") String state,
        @Schema(description = "Postal code.") String pincode) {
}
