package com.revocart.payment.dto.request;

public record UpdateRefundStatusRequest(String status, String failureReason, String note) {
}
