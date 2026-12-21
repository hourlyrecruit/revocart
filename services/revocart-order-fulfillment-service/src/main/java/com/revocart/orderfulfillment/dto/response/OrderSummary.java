package com.revocart.orderfulfillment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderSummary(UUID id, String orderNumber, UUID userId, String status, BigDecimal total,
                           String currency, int itemCount, Instant createdAt, Instant updatedAt,
                           String paymentStatus, String refundStatus) {
    public OrderSummary(UUID id, String orderNumber, UUID userId, String status, BigDecimal total,
                        String currency, int itemCount, Instant createdAt, Instant updatedAt) {
        this(id, orderNumber, userId, status, total, currency, itemCount, createdAt, updatedAt, null, null);
    }
}
