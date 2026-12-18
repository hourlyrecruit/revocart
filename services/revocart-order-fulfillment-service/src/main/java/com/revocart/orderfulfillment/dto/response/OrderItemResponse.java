package com.revocart.orderfulfillment.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemResponse(UUID id, UUID productId, String sku, String name, String imageUrl,
                                String productType, BigDecimal unitPrice, int quantity, BigDecimal lineTotal,
                                String category) {
    public OrderItemResponse(UUID id, UUID productId, String sku, String name, String imageUrl,
                             String productType, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
        this(id, productId, sku, name, imageUrl, productType, unitPrice, quantity, lineTotal, null);
    }
}
