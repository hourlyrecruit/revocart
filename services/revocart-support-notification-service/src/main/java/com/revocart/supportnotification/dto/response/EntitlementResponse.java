package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Warranty entitlement details.")
public record EntitlementResponse(
        @Schema(description = "Warranty entitlement ID.")
        UUID id,
        @Schema(description = "Order ID.")
        UUID orderId,
        @Schema(description = "Order item ID.")
        UUID orderItemId,
        @Schema(description = "Buyer user ID.")
        UUID userId,
        @Schema(description = "Product ID.")
        UUID productId,
        @Schema(description = "Product category ID.")
        UUID categoryId,
        @Schema(description = "Warranty policy ID.")
        UUID policyId,
        @Schema(description = "Warranty policy version.")
        int policyVersion,
        @Schema(description = "Purchase date.")
        LocalDate purchaseDate,
        @Schema(description = "Warranty start date.")
        LocalDate startsAt,
        @Schema(description = "Warranty expiry date.")
        LocalDate expiresAt,
        @Schema(description = "Creation time.")
        Instant createdAt) {
}
