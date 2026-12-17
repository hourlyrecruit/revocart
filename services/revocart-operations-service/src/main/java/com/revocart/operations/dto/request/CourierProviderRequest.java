package com.revocart.operations.dto.request;

public record CourierProviderRequest(String code, String name, String trackingUrlTemplate, String apiBaseUrl,
                                         String apiKeyConfigRef, Boolean manualSelectionAllowed,
                                         Boolean automaticSelection) {
    }
