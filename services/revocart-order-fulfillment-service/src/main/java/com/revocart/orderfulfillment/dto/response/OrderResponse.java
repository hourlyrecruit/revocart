package com.revocart.orderfulfillment.dto.response;

import com.revocart.orderfulfillment.dto.request.ShippingAddress;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(UUID id, String orderNumber, UUID userId, String status, BigDecimal subtotal,
                            BigDecimal shippingFee, BigDecimal total, String currency,
                            String reservationReference, ShippingAddress shippingAddress,
                            List<OrderItemResponse> items, List<OrderHistoryResponse> timeline,
                            Instant createdAt, Instant updatedAt,
                            BigDecimal discountAmount, BigDecimal couponDiscountAmount,
                            BigDecimal taxAmount, BigDecimal cgstAmount, BigDecimal sgstAmount,
                            BigDecimal igstAmount, String couponCode, String fulfillmentMode, UUID storeId,
                            String paymentStatus, String refundStatus) {
    public OrderResponse(UUID id, String orderNumber, UUID userId, String status, BigDecimal subtotal,
                         BigDecimal shippingFee, BigDecimal total, String currency,
                         String reservationReference, ShippingAddress shippingAddress,
                         List<OrderItemResponse> items, List<OrderHistoryResponse> timeline,
                         Instant createdAt, Instant updatedAt) {
        this(id, orderNumber, userId, status, subtotal, shippingFee, total, currency,
                reservationReference, shippingAddress, items, timeline, createdAt, updatedAt,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null, "DELIVERY", null, null, null);
    }
}
