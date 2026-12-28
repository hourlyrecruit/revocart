package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to create a warranty entitlement.")
public record EntitlementRequest(
        @Schema(description = "Order ID for the entitlement.")
        UUID orderId,
        @Schema(description = "Order item ID covered by the warranty.")
        UUID orderItemId,
        @Schema(description = "User ID that owns the entitlement.")
        UUID userId,
        @Schema(description = "Product ID covered by the warranty.")
        UUID productId,
        @Schema(description = "Product category ID. Used to select the warranty policy.")
        UUID categoryId,
        @Schema(description = "Purchase date in ISO yyyy-MM-dd format.")
        String purchaseDate) {
}
