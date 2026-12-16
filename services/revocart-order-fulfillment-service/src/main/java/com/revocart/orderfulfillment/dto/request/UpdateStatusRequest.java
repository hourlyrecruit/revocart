package com.revocart.orderfulfillment.dto.request;

public record UpdateStatusRequest(String targetStatus, String note) {
}
