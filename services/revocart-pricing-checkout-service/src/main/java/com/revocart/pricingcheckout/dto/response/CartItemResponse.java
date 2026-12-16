package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record CartItemResponse(UUID id, UUID productId, String sku, String name, String brand,
                               String imageUrl, String productType, BigDecimal unitPrice, String currency,
                               int quantity, BigDecimal lineTotal) {
}
