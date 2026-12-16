package com.revocart.supportnotification.dto.request;

import java.util.UUID;

public record EntitlementRequest(UUID orderId, UUID orderItemId, UUID userId, UUID productId, UUID categoryId,
                                 String purchaseDate) {
}
