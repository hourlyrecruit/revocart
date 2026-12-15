package com.revocart.pricingcheckout.dto.response;

import java.time.Instant;
import java.util.UUID;

public record CheckoutResponse(UUID checkoutId, UUID orderId, UUID paymentIntentId, String gatewayOrderRef,
                               String status, CheckoutSummary pricingSummary, Instant expiresAt) {}
