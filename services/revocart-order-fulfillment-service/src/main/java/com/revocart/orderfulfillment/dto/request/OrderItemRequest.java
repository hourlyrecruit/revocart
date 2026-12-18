package com.revocart.orderfulfillment.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemRequest(UUID productId, String sku, String name, String imageUrl, String productType,
                              BigDecimal unitPrice, Integer quantity, BigDecimal lineTotal,
                              String hsnSac, BigDecimal gstRate, String category) {
    public OrderItemRequest(UUID productId, String sku, String name, String imageUrl, String productType,
                            BigDecimal unitPrice, Integer quantity, BigDecimal lineTotal) {
        this(productId, sku, name, imageUrl, productType, unitPrice, quantity, lineTotal, null, null, null);
    }
    public OrderItemRequest(UUID productId, String sku, String name, String imageUrl, String productType,
                            BigDecimal unitPrice, Integer quantity, BigDecimal lineTotal, String hsnSac, BigDecimal gstRate) {
        this(productId, sku, name, imageUrl, productType, unitPrice, quantity, lineTotal, hsnSac, gstRate, null);
    }
}
