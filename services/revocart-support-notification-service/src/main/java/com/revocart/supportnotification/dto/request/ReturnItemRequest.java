package com.revocart.supportnotification.dto.request;

import java.util.UUID;

public record ReturnItemRequest(UUID orderItemId, UUID productId, UUID categoryId, Integer quantity) {
}
