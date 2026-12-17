package com.revocart.operations.dto.response;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.UUID;

public record StoreResponse(UUID id, String code, String name, String addressLine1, String addressLine2,
                                String city, String state, String pincode, String phone, String email,
                                String workingDays, LocalTime openTime, LocalTime closeTime,
                                int slotDurationMinutes, int maxBookingsPerSlot,
                                BigDecimal latitude, BigDecimal longitude, boolean active) {
    }
