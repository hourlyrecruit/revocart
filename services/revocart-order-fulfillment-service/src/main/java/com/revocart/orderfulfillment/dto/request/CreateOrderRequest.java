package com.revocart.orderfulfillment.dto.request;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreateOrderRequest(UUID userId, String reservationReference, List<OrderItemRequest> items,
                                 BigDecimal subtotal, BigDecimal shippingFee, BigDecimal total,
                                 String currency, ShippingAddress shippingAddress,
                                 BigDecimal discountAmount, BigDecimal couponDiscountAmount,
                                 BigDecimal taxAmount, BigDecimal cgstAmount, BigDecimal sgstAmount,
                                 BigDecimal igstAmount, String couponCode, String fulfillmentMode,
                                 UUID storeId) {
    public CreateOrderRequest(UUID userId, String reservationReference, List<OrderItemRequest> items,
                              BigDecimal subtotal, BigDecimal shippingFee, BigDecimal total,
                              String currency, ShippingAddress shippingAddress) {
        this(userId, reservationReference, items, subtotal, shippingFee, total, currency, shippingAddress,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null, "DELIVERY", null);
    }
}
