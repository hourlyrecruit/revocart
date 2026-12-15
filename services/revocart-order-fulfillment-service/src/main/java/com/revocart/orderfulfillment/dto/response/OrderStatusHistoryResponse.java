package com.revocart.orderfulfillment.dto.response;
import java.time.Instant;
public record OrderStatusHistoryResponse(String fromStatus, String toStatus, String actorId,
 String actorType, String reason, Instant createdAt) {}
