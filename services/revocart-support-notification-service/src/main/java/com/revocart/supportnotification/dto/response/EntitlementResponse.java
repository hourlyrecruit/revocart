package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record EntitlementResponse(UUID id, UUID orderId, UUID orderItemId, UUID userId, UUID productId,
                                  UUID categoryId, UUID policyId, int policyVersion, LocalDate purchaseDate,
                                  LocalDate startsAt, LocalDate expiresAt, Instant createdAt) {
}
