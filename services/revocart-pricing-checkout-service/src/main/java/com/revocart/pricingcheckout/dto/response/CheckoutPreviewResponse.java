package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CheckoutPreviewResponse(List<CartItemResponse> items, int itemCount, BigDecimal subtotal,
                                      BigDecimal shippingFee, BigDecimal total, String currency,
                                      BigDecimal discountAmount, BigDecimal couponDiscountAmount,
                                      BigDecimal taxAmount, BigDecimal cgstAmount, BigDecimal sgstAmount,
                                      BigDecimal igstAmount, String couponCode, String fulfillmentMode,
                                      String shippingZoneName, Integer etaMinDays, Integer etaMaxDays) {
    public CheckoutPreviewResponse(List<CartItemResponse> items, int itemCount, BigDecimal subtotal,
                                   BigDecimal shippingFee, BigDecimal total, String currency) {
        this(items, itemCount, subtotal, shippingFee, total, currency, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, "DELIVERY",
                null, null, null);
    }
}
