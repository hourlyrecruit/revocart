package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Request to cancel order items.")
public record CancelItemsRequest(
        @Schema(description = "Cancellation reason.") String reason,
        @Schema(description = "Order items to cancel.") List<FulfillmentItemRequest> items) {
}
