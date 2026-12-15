package com.revocart.orderfulfillment.domain;

public enum ShipmentStatus {
    CREATED, LABEL_GENERATED, PICKUP_SCHEDULED, IN_TRANSIT,
    OUT_FOR_DELIVERY, DELIVERED, DELIVERY_EXCEPTION, RTO_INITIATED, CANCELLED
}
