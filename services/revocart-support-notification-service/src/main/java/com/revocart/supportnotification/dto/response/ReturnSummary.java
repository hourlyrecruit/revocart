package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ReturnSummary(UUID id, String returnReference, UUID orderId, String orderNumber, UUID userId,
                            String status, String returnMethod, String reason, Instant createdAt,
                            Instant updatedAt) {
}
