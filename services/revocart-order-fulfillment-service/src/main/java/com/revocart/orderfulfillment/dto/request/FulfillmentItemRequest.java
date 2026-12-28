package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Order item reference for a fulfillment request.")
public record FulfillmentItemRequest(
        @Schema(description = "Order item ID.") UUID orderItemId,
        @Schema(description = "Quantity.") Integer quantity) {
}
