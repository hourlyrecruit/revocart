package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.response.CartResponse;
import com.revocart.pricingcheckout.dto.response.CheckoutPreviewResponse;

import java.util.Map;
import java.util.UUID;

public interface CartCheckoutService {
    CartResponse getCart(UUID customerId);

    CartResponse addItem(UUID customerId, UUID productId, int quantity);

    CartResponse updateItem(UUID customerId, UUID itemId, int quantity);

    CartResponse removeItem(UUID customerId, UUID itemId);

    CartResponse clearCart(UUID customerId);

    CheckoutPreviewResponse preview(UUID customerId);

    CheckoutPreviewResponse preview(UUID customerId, String couponCode, String fulfillmentMode,
                                   UUID storeId, String state, String city, String pincode);

    Map<String, Object> placeOrder(UUID customerId, CheckoutRequest request);

    Map<String, Object> placeOrder(UUID customerId, CheckoutRequest request, String idempotencyKey);
}
