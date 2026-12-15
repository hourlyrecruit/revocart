package com.revocart.orderfulfillment.dto.response;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
public record OrderReturnResponse(UUID id, String type, String reason, String status,
 UUID replacementOrderId, String refundStatus, Instant requestedAt, Instant decidedAt,
 List<ReturnItemResponse> items) {}
