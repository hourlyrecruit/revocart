package com.revocart.orderfulfillment.dto.request;

import java.util.UUID;

public record FulfillmentItemRequest(UUID orderItemId, Integer quantity) {
}
