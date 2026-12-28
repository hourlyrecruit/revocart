package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "One item to return.")
public record ReturnItemRequest(
        @Schema(description = "Order item ID to return.")
        UUID orderItemId,
        @Schema(description = "Product ID for the returned item.")
        UUID productId,
        @Schema(description = "Optional category ID. Used to select the return policy.")
        UUID categoryId,
        @Schema(description = "Return quantity. Must be at least 1 and no more than the ordered quantity.")
        Integer quantity) {
}
