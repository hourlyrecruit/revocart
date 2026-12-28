package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Request to make an offer on a selling request.")
public record OfferRequest(
        @Schema(description = "Offer amount.") BigDecimal amount,
        @Schema(description = "Optional notes.") String notes) {
}
