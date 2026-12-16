package com.revocart.orderfulfillment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CancellationResponse(UUID id, String cancellationReference, UUID orderId,
                                   String cancellationType, String reason, BigDecimal refundAmount,
                                   String status, UUID createdBy, Instant createdAt,
                                   List<Map<String, Object>> items) {
}
