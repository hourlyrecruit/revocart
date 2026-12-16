package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PolicyResponse(UUID id, UUID categoryId, int version, LocalDate effectiveFrom,
                             LocalDate effectiveTo, int warrantyMonths, String policyText, boolean active,
                             UUID createdBy, Instant createdAt) {
}
