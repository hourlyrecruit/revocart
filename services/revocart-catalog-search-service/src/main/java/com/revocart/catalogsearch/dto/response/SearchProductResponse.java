package com.revocart.catalogsearch.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record SearchProductResponse(UUID id, String sku, String name, String brand, String category,
                                    String model, String description, String productType, BigDecimal price,
                                    BigDecimal comparePrice, BigDecimal discountPercent, String currency,
                                    String imageUrl, boolean featured, String status) {
}
