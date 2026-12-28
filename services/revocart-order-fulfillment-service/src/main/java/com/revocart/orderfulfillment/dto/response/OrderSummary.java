package com.revocart.orderfulfillment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Order summary.")
public record OrderSummary(
        @Schema(description = "Order ID.") UUID id,
        @Schema(description = "Order number.") String orderNumber,
        @Schema(description = "Buyer user ID.") UUID userId,
        @Schema(description = "Order status.") String status,
        @Schema(description = "Order total.") BigDecimal total,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Number of items.") int itemCount,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt,
        @Schema(description = "Payment status, if available.") String paymentStatus,
        @Schema(description = "Refund status, if available.") String refundStatus) {
    public OrderSummary(UUID id, String orderNumber, UUID userId, String status, BigDecimal total,
                        String currency, int itemCount, Instant createdAt, Instant updatedAt) {
        this(id, orderNumber, userId, status, total, currency, itemCount, createdAt, updatedAt, null, null);
    }
}
