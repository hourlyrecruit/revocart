package com.revocart.payment.dto.request;

import java.math.BigDecimal;

public record CreateRefundRequest(BigDecimal amount, String reason, String idempotencyKey) {
}
