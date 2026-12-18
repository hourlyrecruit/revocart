package com.revocart.operations.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record RepairBookingResponse(
        UUID id,
        String device,
        String issue,
        BigDecimal estimate,
        String status,
        LocalDate date,
        String slot
) {
}