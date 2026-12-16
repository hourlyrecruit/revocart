package com.revocart.pricingcheckout.dto.request;

import java.util.UUID;

public record AddItemRequest(UUID productId, Integer quantity) {
}
