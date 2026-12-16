package com.revocart.supportnotification.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ReturnPolicyResponse(UUID id, UUID categoryId, int version, LocalDate effectiveFrom,
                                   LocalDate effectiveTo, int returnWindowDays, boolean fullRefundAllowed,
                                   boolean partialRefundAllowed, BigDecimal restockingFeePercent,
                                   String policyText, boolean active, UUID createdBy, Instant createdAt) {
}
