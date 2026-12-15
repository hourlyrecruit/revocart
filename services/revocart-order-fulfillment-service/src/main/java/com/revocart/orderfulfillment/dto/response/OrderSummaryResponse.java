package com.revocart.orderfulfillment.dto.response;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
public record OrderSummaryResponse(UUID id, String orderNumber, String status, String paymentStatus,
 BigDecimal grandTotal, String currency, Instant createdAt) {}
