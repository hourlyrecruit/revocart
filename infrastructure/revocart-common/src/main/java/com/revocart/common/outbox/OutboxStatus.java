package com.revocart.common.outbox;

public enum OutboxStatus {
    PENDING,
    PUBLISHED,
    FAILED
}