package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CartResponse(UUID cartId, List<CartItemResponse> items, int itemCount, BigDecimal subtotal,
                           String currency, Instant updatedAt) {
}
