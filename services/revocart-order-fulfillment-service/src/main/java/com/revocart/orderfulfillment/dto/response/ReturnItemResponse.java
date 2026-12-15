package com.revocart.orderfulfillment.dto.response;
import java.util.UUID;
public record ReturnItemResponse(UUID orderItemId, int quantity) {}
