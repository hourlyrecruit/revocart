package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Shopping cart details.")
public record CartResponse(
        @Schema(description = "Cart ID.") UUID cartId,
        @Schema(description = "Cart items.") List<CartItemResponse> items,
        @Schema(description = "Number of items.") int itemCount,
        @Schema(description = "Cart subtotal.") BigDecimal subtotal,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
