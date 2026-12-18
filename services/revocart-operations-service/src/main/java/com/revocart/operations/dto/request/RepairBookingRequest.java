package com.revocart.operations.dto.request;

import java.time.LocalDate;
import java.util.UUID;

public record RepairBookingRequest(
        String device,
        String issue,
        UUID storeId,
        LocalDate date,
        String slot,
        String notes
) {
}