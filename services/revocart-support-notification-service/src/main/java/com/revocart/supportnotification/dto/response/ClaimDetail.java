package com.revocart.supportnotification.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ClaimDetail(UUID id, String claimReference, UUID entitlementId, UUID userId,
                          String issueDescription, String status, String resolution, String resolutionNotes,
                          String inspectionOutcome, String inspectionNotes, boolean additionalChargeRequired,
                          BigDecimal additionalChargeAmount, String additionalChargeStatus,
                          BigDecimal refundAmount, BigDecimal costAmount, String costNotes,
                          Instant createdAt, Instant updatedAt, Instant closedAt,
                          List<Map<String, Object>> events, List<Map<String, Object>> appointments) {
}
