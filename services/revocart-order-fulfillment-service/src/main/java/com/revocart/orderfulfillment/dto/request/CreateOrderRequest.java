package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to create an order.")
public record CreateOrderRequest(
        @Schema(description = "Buyer user ID.") UUID userId,
        @Schema(description = "Inventory reservation reference.") String reservationReference,
        @Schema(description = "Order items.") List<OrderItemRequest> items,
        @Schema(description = "Order subtotal before discounts and taxes.") BigDecimal subtotal,
        @Schema(description = "Shipping fee.") BigDecimal shippingFee,
        @Schema(description = "Order total.") BigDecimal total,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Shipping address.") ShippingAddress shippingAddress,
        @Schema(description = "Total discount amount.") BigDecimal discountAmount,
        @Schema(description = "Coupon discount amount.") BigDecimal couponDiscountAmount,
        @Schema(description = "Total tax amount.") BigDecimal taxAmount,
        @Schema(description = "CGST amount.") BigDecimal cgstAmount,
        @Schema(description = "SGST amount.") BigDecimal sgstAmount,
        @Schema(description = "IGST amount.") BigDecimal igstAmount,
        @Schema(description = "Optional coupon code.") String couponCode,
        @Schema(description = "Fulfillment mode.") String fulfillmentMode,
        @Schema(description = "Store ID for store fulfillment, if applicable.") UUID storeId) {
    public CreateOrderRequest(UUID userId, String reservationReference, List<OrderItemRequest> items,
                              BigDecimal subtotal, BigDecimal shippingFee, BigDecimal total,
                              String currency, ShippingAddress shippingAddress) {
        this(userId, reservationReference, items, subtotal, shippingFee, total, currency, shippingAddress,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null, "DELIVERY", null);
    }
}
