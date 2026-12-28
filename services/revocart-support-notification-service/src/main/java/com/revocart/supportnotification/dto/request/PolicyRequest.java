package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to create a warranty policy.")
public record PolicyRequest(
        @Schema(description = "Product category ID.")
        UUID categoryId,
        @Schema(description = "Policy start date in ISO yyyy-MM-dd format.")
        String effectiveFrom,
        @Schema(description = "Optional policy end date in ISO yyyy-MM-dd format.")
        String effectiveTo,
        @Schema(description = "Warranty duration in months. Must be greater than zero.")
        Integer warrantyMonths,
        @Schema(description = "Warranty policy text. Must not be blank.")
        String policyText) {
}
