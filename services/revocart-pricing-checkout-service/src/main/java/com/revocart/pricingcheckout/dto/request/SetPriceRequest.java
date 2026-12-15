package com.revocart.pricingcheckout.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public record SetPriceRequest(
        @DecimalMin(value = "0.00") @Digits(integer = 10, fraction = 2) BigDecimal baseMrp,
        @NotNull @DecimalMin(value = "0.00") @Digits(integer = 10, fraction = 2) BigDecimal sellingPrice,
        @Pattern(regexp = "[A-Z]{3}") String currency
) {}
