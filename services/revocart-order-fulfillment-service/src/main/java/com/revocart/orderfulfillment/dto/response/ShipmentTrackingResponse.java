package com.revocart.orderfulfillment.dto.response;
import java.time.Instant;
public record ShipmentTrackingResponse(String carrierEventId, String carrierStatus, String mappedStatus,
 String location, Instant occurredAt, Instant receivedAt) {}
