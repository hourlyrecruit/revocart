package com.revocart.orderfulfillment.dto.response;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
public record OrderDetailResponse(UUID id, String orderNumber, UUID buyerId, UUID checkoutId,
 String status, String paymentStatus, BigDecimal subtotal, BigDecimal discountTotal,
 BigDecimal taxTotal, BigDecimal shippingFee, BigDecimal grandTotal, String currency,
 Object shippingAddress, Instant createdAt, Instant updatedAt, List<OrderItemResponse> items,
 List<OrderStatusHistoryResponse> history, List<ShipmentResponse> shipments,
 List<OrderReturnResponse> returns) {}
