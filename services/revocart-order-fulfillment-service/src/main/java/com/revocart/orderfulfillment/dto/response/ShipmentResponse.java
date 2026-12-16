package com.revocart.orderfulfillment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ShipmentResponse(UUID id, String shipmentReference, UUID orderId, UUID storeId,
                               String fulfillmentType, String status, String courierProvider,
                               String trackingNumber, BigDecimal shippingFee, BigDecimal subsidyAmount,
                               String trackingUrl, String manualTrackingNote, Instant shippedAt,
                               Instant deliveredAt, Instant createdAt, Instant updatedAt,
                               List<Map<String, Object>> items) {
}
