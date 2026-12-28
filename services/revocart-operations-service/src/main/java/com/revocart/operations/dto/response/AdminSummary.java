package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Selling request summary for staff.")
public record AdminSummary(
        @Schema(description = "Selling request ID.") UUID id,
        @Schema(description = "Selling request reference.") String requestReference,
        @Schema(description = "Customer ID.") UUID customerId,
        @Schema(description = "Customer name.") String customerName,
        @Schema(description = "Customer phone number.") String customerPhone,
        @Schema(description = "Request status.") String status,
        @Schema(description = "Device category.") String deviceCategory,
        @Schema(description = "Brand.") String brand,
        @Schema(description = "Model.") String model,
        @Schema(description = "Visit type.") String visitType,
        @Schema(description = "Preferred start time.") Instant preferredStart,
        @Schema(description = "Offer amount.") BigDecimal offerAmount,
        @Schema(description = "Offer currency.") String offerCurrency,
        @Schema(description = "Customer decision.") String customerDecision,
        @Schema(description = "Number of attachments.") int attachmentCount,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
