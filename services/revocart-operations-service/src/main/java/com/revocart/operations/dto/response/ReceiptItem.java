package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Purchase order item to receive.")
public record ReceiptItem(
        @Schema(description = "Purchase order item ID.") UUID purchaseOrderItemId,
        @Schema(description = "Quantity received.") Integer quantityReceived) {
}
