package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to create a return request.")
public record CreateReturnRequest(
        @Schema(description = "Order ID that contains the items to return.")
        UUID orderId,
        @Schema(description = "Return method: STORE_HANDOVER or HOME_PICKUP.")
        String returnMethod,
        @Schema(description = "Pickup address. Required for HOME_PICKUP.")
        String pickupAddress,
        @Schema(description = "Reason for the return.")
        String reason,
        @Schema(description = "List of order items to return. At least one item is required.")
        List<ReturnItemRequest> items) {
}
