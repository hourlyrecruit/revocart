package com.revocart.pricingcheckout.service.impl;

import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.response.CartResponse;
import com.revocart.pricingcheckout.dto.response.CheckoutPreviewResponse;
import com.revocart.pricingcheckout.repository.CartCheckoutRepository;
import com.revocart.pricingcheckout.service.CartCheckoutService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class CartCheckoutServiceImpl implements CartCheckoutService {

    private final CartCheckoutRepository repository;

    public CartCheckoutServiceImpl(CartCheckoutRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public CartResponse getCart(UUID customerId) {
        return repository.getCart(customerId);
    }

    @Override
    @Transactional
    public CartResponse addItem(UUID customerId, UUID productId, int quantity) {
        return repository.addItem(customerId, productId, quantity);
    }

    @Override
    @Transactional
    public CartResponse updateItem(UUID customerId, UUID itemId, int quantity) {
        return repository.updateItem(customerId, itemId, quantity);
    }

    @Override
    @Transactional
    public CartResponse removeItem(UUID customerId, UUID itemId) {
        return repository.removeItem(customerId, itemId);
    }

    @Override
    @Transactional
    public CartResponse clearCart(UUID customerId) {
        return repository.clearCart(customerId);
    }

    @Override
    @Transactional(readOnly = true)
    public CheckoutPreviewResponse preview(UUID customerId) {
        return repository.preview(customerId);
    }

    @Override
    @Transactional(readOnly = true)
    public CheckoutPreviewResponse preview(UUID customerId, String couponCode, String fulfillmentMode,
                                           UUID storeId, String state, String city, String pincode) {
        return repository.preview(customerId, couponCode, fulfillmentMode, storeId, state, city, pincode);
    }

    @Override
    public Map<String, Object> placeOrder(UUID customerId, CheckoutRequest request) {
        return repository.placeOrder(customerId, request);
    }

    @Override
    public Map<String, Object> placeOrder(UUID customerId, CheckoutRequest request, String idempotencyKey) {
        return repository.placeOrder(customerId, request, idempotencyKey);
    }
}
