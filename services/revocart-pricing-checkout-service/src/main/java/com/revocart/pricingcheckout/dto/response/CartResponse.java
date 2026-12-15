package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CartResponse(UUID cartId, String currency, List<CartLine> items, BigDecimal subtotal) {
    public record CartLine(UUID productId, int quantity, BigDecimal unitPrice, BigDecimal lineTotal,
                           String availability) {}
}
