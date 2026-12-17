package com.revocart.operations.dto.request;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CreateSellingRequest(
            String deviceCategory, String brand, String model, String variant, String storage,
            Integer purchaseYear, String imeiSerial, Map<String, Object> conditionChecklist,
            List<String> accessories, String customerNotes,
            String visitType, UUID preferredStoreId, Instant preferredStart, Instant preferredEnd,
            String addressLine1, String addressLine2, String city, String state, String pincode,
            String customerName, String customerPhone, String customerEmail
    ) {
    }
