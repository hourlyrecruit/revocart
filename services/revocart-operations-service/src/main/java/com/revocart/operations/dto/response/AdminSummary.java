package com.revocart.operations.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminSummary(UUID id, String requestReference, UUID customerId, String customerName,
                               String customerPhone, String status, String deviceCategory,
                               String brand, String model, String visitType, Instant preferredStart,
                               BigDecimal offerAmount, String offerCurrency, String customerDecision,
                               int attachmentCount, Instant createdAt, Instant updatedAt) {
    }
