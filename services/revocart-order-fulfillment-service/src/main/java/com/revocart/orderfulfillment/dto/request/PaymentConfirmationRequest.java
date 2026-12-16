package com.revocart.orderfulfillment.dto.request;

import java.util.UUID;

public record PaymentConfirmationRequest(UUID actorId, String paymentId, String paymentReference) {
}
