package com.revocart.operations.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CustomerSummary(UUID id, String requestReference, String status, String deviceCategory,
                                  String brand, String model, String variant, String visitType,
                                  Instant preferredStart, BigDecimal offerAmount, String offerCurrency,
                                  String customerDecision, int attachmentCount,
                                  Instant createdAt, Instant updatedAt) {
    }
