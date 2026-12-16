package com.revocart.orderfulfillment.dto.request;

public record UpdateShipmentRequest(String status, String courierProvider, String trackingNumber,
                                    String trackingUrl, String manualTrackingNote) {
}
