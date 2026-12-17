package com.revocart.operations.dto.request;

public record RecordPaymentRequest(String outcome, String method, String reference,
                                       String failureReason) {
    }
