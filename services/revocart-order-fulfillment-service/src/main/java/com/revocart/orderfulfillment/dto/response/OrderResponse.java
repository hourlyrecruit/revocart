package com.revocart.orderfulfillment.dto.response;

import com.revocart.orderfulfillment.dto.request.ShippingAddress;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Order details.")
public record OrderResponse(
        @Schema(description = "Order ID.") UUID id,
        @Schema(description = "Order number.") String orderNumber,
        @Schema(description = "Buyer user ID.") UUID userId,
        @Schema(description = "Order status.") String status,
        @Schema(description = "Order subtotal before discounts and taxes.") BigDecimal subtotal,
        @Schema(description = "Shipping fee.") BigDecimal shippingFee,
        @Schema(description = "Order total.") BigDecimal total,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Inventory reservation reference.") String reservationReference,
        @Schema(description = "Shipping address.") ShippingAddress shippingAddress,
        @Schema(description = "Order items.") List<OrderItemResponse> items,
        @Schema(description = "Order status history.") List<OrderHistoryResponse> timeline,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt,
        @Schema(description = "Total discount amount.") BigDecimal discountAmount,
        @Schema(description = "Coupon discount amount.") BigDecimal couponDiscountAmount,
        @Schema(description = "Total tax amount.") BigDecimal taxAmount,
        @Schema(description = "CGST amount.") BigDecimal cgstAmount,
        @Schema(description = "SGST amount.") BigDecimal sgstAmount,
        @Schema(description = "IGST amount.") BigDecimal igstAmount,
        @Schema(description = "Coupon code, if used.") String couponCode,
        @Schema(description = "Fulfillment mode.") String fulfillmentMode,
        @Schema(description = "Store ID for store fulfillment, if applicable.") UUID storeId,
        @Schema(description = "Payment status, if available.") String paymentStatus,
        @Schema(description = "Refund status, if available.") String refundStatus) {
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
