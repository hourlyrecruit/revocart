package com.revocart.supportnotification.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ClaimSummary(UUID id, String claimReference, UUID entitlementId, UUID userId,
                           String issueDescription, String status, String resolution, BigDecimal refundAmount,
                           BigDecimal costAmount, Instant createdAt, Instant updatedAt) {
}
