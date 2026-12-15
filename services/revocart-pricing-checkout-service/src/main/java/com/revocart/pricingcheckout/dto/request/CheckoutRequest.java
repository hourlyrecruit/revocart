package com.revocart.pricingcheckout.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CheckoutRequest(
        @Size(max = 64) String couponCode,
        @NotBlank @Size(max = 200) String fullName,
        @NotBlank @Size(max = 200) String addressLine1,
        @Size(max = 200) String addressLine2,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 100) String state,
        @NotBlank @Size(min = 5, max = 12) String postalCode,
        @NotBlank @jakarta.validation.constraints.Pattern(regexp = "[A-Za-z]{2}") String countryCode,
        @Size(max = 20) String phone
) {}
