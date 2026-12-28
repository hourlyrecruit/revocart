package com.revocart.operations.dto.request;

import com.revocart.operations.dto.response.ReceiptItem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Request to receive purchase order items.")
public record ReceiveRequest(
        @Schema(description = "Idempotency key.") String idempotencyKey,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "Received items.") List<ReceiptItem> items) {
}
