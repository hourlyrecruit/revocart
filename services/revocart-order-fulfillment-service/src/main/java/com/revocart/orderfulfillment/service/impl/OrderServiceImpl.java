package com.revocart.orderfulfillment.service.impl;

import com.revocart.orderfulfillment.dto.request.CreateOrderRequest;
import com.revocart.orderfulfillment.dto.request.PaymentConfirmationRequest;
import com.revocart.orderfulfillment.dto.request.UpdateStatusRequest;
import com.revocart.orderfulfillment.dto.response.OrderResponse;
import com.revocart.orderfulfillment.dto.response.OrderSummary;
import com.revocart.orderfulfillment.dto.response.PageResponse;
import com.revocart.orderfulfillment.repository.OrderRepository;
import com.revocart.orderfulfillment.service.OrderService;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class OrderServiceImpl implements OrderService {

    private final OrderRepository repository;

    public OrderServiceImpl(OrderRepository repository) {
        this.repository = repository;
    }

    @Override
    public OrderResponse createInternal(CreateOrderRequest request) {
        return repository.createInternal(request);
    }

    @Override
    public OrderResponse createInternal(CreateOrderRequest request, String idempotencyKey) {
        return repository.createInternal(request, idempotencyKey);
    }

    @Override
    public PageResponse<OrderSummary> listOwn(UUID userId, String status, String query, int page, int size) {
        return repository.listOwn(userId, status, query, page, size);
    }

    @Override
    public OrderResponse getOwn(UUID userId, UUID orderId) {
        return repository.getOwn(userId, orderId);
    }

    @Override
    public OrderResponse getInternal(UUID orderId) {
        return repository.getInternal(orderId);
    }

    @Override
    public PageResponse<OrderSummary> listAdmin(String status, String query, int page, int size) {
        return repository.listAdmin(status, query, page, size);
    }

    @Override
    public OrderResponse getAdmin(UUID orderId) {
        return repository.getAdmin(orderId);
    }

    @Override
    public OrderResponse markPaymentConfirmedInternal(UUID orderId, PaymentConfirmationRequest request) {
        return repository.markPaymentConfirmedInternal(orderId, request);
    }

    @Override
    public OrderResponse cancelOwn(UUID userId, UUID orderId) {
        return repository.cancelOwn(userId, orderId);
    }

    @Override
    public OrderResponse cancelInternal(UUID orderId, UUID actorId, String reason) {
        return repository.cancelInternal(orderId, actorId, reason);
    }

    @Override
    public OrderResponse adminUpdateStatus(UUID actorId, UUID orderId, UpdateStatusRequest request) {
        return repository.adminUpdateStatus(actorId, orderId, request);
    }

    @Override
    public Map<String, Object> stats() {
        return repository.stats();
    }
}
