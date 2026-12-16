package com.revocart.payment.dto.request;

import java.util.UUID;

public record CreatePaymentRequest(UUID orderId, String method) {
}
