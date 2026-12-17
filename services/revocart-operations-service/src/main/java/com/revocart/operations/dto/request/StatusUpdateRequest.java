package com.revocart.operations.dto.request;

public record StatusUpdateRequest(String status, String note, String customerVisibleMessage, String internalNote) {
    }
