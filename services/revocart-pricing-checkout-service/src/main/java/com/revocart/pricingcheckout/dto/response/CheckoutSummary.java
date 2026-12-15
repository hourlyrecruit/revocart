package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;

public record CheckoutSummary(BigDecimal subtotal, BigDecimal discountTotal, BigDecimal taxTotal,
                              BigDecimal shippingFee, BigDecimal grandTotal, String currency) {}
