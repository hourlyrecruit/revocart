package com.revocart.pricingcheckout.dto.request;

import java.math.BigDecimal;

public record ShippingQuoteRequest(String pincode, String city, String state, BigDecimal subtotal) {
}
