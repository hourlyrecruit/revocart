package com.revocart.pricingcheckout.dto.request;

import com.revocart.pricingcheckout.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.util.Locale;
import java.util.UUID;

public record CheckoutRequest(ShippingAddress shippingAddress, String couponCode, String fulfillmentMode,
                              UUID storeId, String paymentMethod, String pickupContactName,
                              String pickupContactPhone) {
    public CheckoutRequest(ShippingAddress shippingAddress) {
        this(shippingAddress, null, "DELIVERY", null, null, null, null);
    }

    public CheckoutRequest(ShippingAddress shippingAddress, String couponCode, String fulfillmentMode,
                           UUID storeId, String paymentMethod) {
        this(shippingAddress, couponCode, fulfillmentMode, storeId, paymentMethod, null, null);
    }

    public CheckoutRequest {
        String mode = fulfillmentMode == null || fulfillmentMode.isBlank() ? "DELIVERY"
                : fulfillmentMode.trim().toUpperCase(Locale.ROOT);
        if (!"DELIVERY".equals(mode) && !"PICKUP".equals(mode)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FULFILLMENT_MODE",
                    "Fulfillment mode must be DELIVERY or PICKUP.");
        }
        fulfillmentMode = mode;
        if ("DELIVERY".equals(mode)) {
            if (shippingAddress == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                        "Shipping address is required.");
            }
            require(shippingAddress.fullName(), "Full name is required.");
            require(shippingAddress.phone(), "Phone number is required.");
            require(shippingAddress.line1(), "Address line 1 is required.");
            require(shippingAddress.city(), "City is required.");
            require(shippingAddress.state(), "State is required.");
            require(shippingAddress.pincode(), "Pincode is required.");
        } else if (storeId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Store is required for store pickup.");
        }
    }

    private static void require(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
        }
    }
}
