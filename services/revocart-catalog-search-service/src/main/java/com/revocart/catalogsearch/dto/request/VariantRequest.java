package com.revocart.catalogsearch.dto.request;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record VariantRequest(String sku, String name, BigDecimal priceOverride, Map<String, Object> attributes,
                             String imageUrl, String status) {
}
