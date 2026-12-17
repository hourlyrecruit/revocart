package com.revocart.operations.dto.request;

import java.math.BigDecimal;
import java.time.LocalTime;

public record StoreRequest(String code, String name, String addressLine1, String addressLine2,
                               String city, String state, String pincode, String phone, String email,
                               String workingDays, LocalTime openTime, LocalTime closeTime,
                               Integer slotDurationMinutes, Integer maxBookingsPerSlot,
                               BigDecimal latitude, BigDecimal longitude, Boolean active) {
    }
