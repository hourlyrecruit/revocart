package com.revocart.payment.domain;

public enum PaymentStatus {
    CREATED, AUTHORIZED, CAPTURED, FAILED, RECONCILIATION_REQUIRED,
    PARTIALLY_REFUNDED, REFUNDED
}
