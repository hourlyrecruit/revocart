package com.revocart.orderfulfillment.service;

import com.revocart.orderfulfillment.dto.request.CreateOrderRequest;
import com.revocart.orderfulfillment.dto.request.PaymentConfirmationRequest;
import com.revocart.orderfulfillment.dto.request.UpdateStatusRequest;
import com.revocart.orderfulfillment.dto.response.OrderResponse;
import com.revocart.orderfulfillment.dto.response.OrderSummary;
import com.revocart.orderfulfillment.dto.response.PageResponse;

import java.util.Map;
import java.util.UUID;

public interface OrderService {

    OrderResponse createInternal(CreateOrderRequest request);

    OrderResponse createInternal(CreateOrderRequest request, String idempotencyKey);

    PageResponse<OrderSummary> listOwn(UUID userId, String status, String query, int page, int size);

    OrderResponse getOwn(UUID userId, UUID orderId);

    OrderResponse getInternal(UUID orderId);

    PageResponse<OrderSummary> listAdmin(String status, String query, int page, int size);

    OrderResponse getAdmin(UUID orderId);

    OrderResponse markPaymentConfirmedInternal(UUID orderId, PaymentConfirmationRequest request);

    OrderResponse cancelOwn(UUID userId, UUID orderId);

    OrderResponse cancelInternal(UUID orderId, UUID actorId, String reason);

    OrderResponse adminUpdateStatus(UUID actorId, UUID orderId, UpdateStatusRequest request);

    Map<String, Object> stats();
}
