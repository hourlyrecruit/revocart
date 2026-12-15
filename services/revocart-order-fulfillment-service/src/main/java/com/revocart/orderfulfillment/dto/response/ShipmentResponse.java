package com.revocart.orderfulfillment.dto.response;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
public record ShipmentResponse(UUID id, UUID orderId, UUID returnId, String direction, String carrierCode,
 String trackingNumber, String awbRef, String labelS3Key, String status, Instant createdAt,
 Instant updatedAt, List<ShipmentTrackingResponse> tracking) {}
