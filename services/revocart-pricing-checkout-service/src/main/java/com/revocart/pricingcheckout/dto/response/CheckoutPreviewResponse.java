package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Checkout preview with totals.")
public record CheckoutPreviewResponse(
        @Schema(description = "Cart items.") List<CartItemResponse> items,
        @Schema(description = "Number of items.") int itemCount,
        @Schema(description = "Cart subtotal.") BigDecimal subtotal,
        @Schema(description = "Shipping fee.") BigDecimal shippingFee,
        @Schema(description = "Order total.") BigDecimal total,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Total discount amount.") BigDecimal discountAmount,
        @Schema(description = "Coupon discount amount.") BigDecimal couponDiscountAmount,
        @Schema(description = "Total tax amount.") BigDecimal taxAmount,
        @Schema(description = "CGST amount.") BigDecimal cgstAmount,
        @Schema(description = "SGST amount.") BigDecimal sgstAmount,
        @Schema(description = "IGST amount.") BigDecimal igstAmount,
        @Schema(description = "Coupon code, if applied.") String couponCode,
        @Schema(description = "Fulfillment mode.") String fulfillmentMode,
        @Schema(description = "Shipping zone name, if matched.") String shippingZoneName,
        @Schema(description = "Minimum delivery days.") Integer etaMinDays,
        @Schema(description = "Maximum delivery days.") Integer etaMaxDays) {
    public CheckoutPreviewResponse(List<CartItemResponse> items, int itemCount, BigDecimal subtotal,
                                   BigDecimal shippingFee, BigDecimal total, String currency) {
        this(items, itemCount, subtotal, shippingFee, total, currency, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, "DELIVERY",
                null, null, null);
    }
}
