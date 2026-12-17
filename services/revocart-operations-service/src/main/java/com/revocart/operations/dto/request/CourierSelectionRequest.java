package com.revocart.operations.dto.request;

public record CourierSelectionRequest(String state, String city, String pincode, String preferredProviderCode,
                                          String overrideProviderCode, Boolean includeManual) {
    }
