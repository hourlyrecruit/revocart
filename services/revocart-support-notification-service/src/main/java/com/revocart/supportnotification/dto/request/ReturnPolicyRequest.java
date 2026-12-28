package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Request to create a return policy.")
public record ReturnPolicyRequest(
        @Schema(description = "Product category ID.")
        UUID categoryId,
        @Schema(description = "Policy start date in ISO yyyy-MM-dd format.")
        String effectiveFrom,
        @Schema(description = "Optional policy end date in ISO yyyy-MM-dd format.")
        String effectiveTo,
        @Schema(description = "Return window in days. Must be greater than zero.")
        Integer returnWindowDays,
        @Schema(description = "True if full-quantity returns are allowed.")
        Boolean fullRefundAllowed,
        @Schema(description = "True if partial-quantity returns are allowed.")
        Boolean partialRefundAllowed,
        @Schema(description = "Restocking fee percent. Must be between 0 and 100.")
        BigDecimal restockingFeePercent,
        @Schema(description = "Return policy text. Must not be blank.")
        String policyText) {
}
