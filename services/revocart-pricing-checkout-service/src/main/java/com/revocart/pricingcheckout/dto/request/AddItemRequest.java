package com.revocart.pricingcheckout.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to add an item to the cart.")
public record AddItemRequest(
        @Schema(description = "Product ID to add.") UUID productId,
        @Schema(description = "Quantity to add.") Integer quantity) {
}
