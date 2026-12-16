package com.revocart.catalogsearch.dto.request;

import java.math.BigDecimal;
import java.util.Map;

public record SearchRequest(String query, String category, String brand, String model, String productType,
                            BigDecimal priceMin, BigDecimal priceMax, BigDecimal discountMin, BigDecimal discountMax,
                            Boolean featured, String variantSku, Map<String, String> attributes,
                            String sort, Integer page, Integer size) {
}
