package com.revocart.operations.dto.request;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ItemRequest(UUID productId, String sku, String description, String deviceCategory,
                              String brand, String model, String conditionGrade, List<String> serialNumbers,
                              List<String> imeiNumbers, Integer quantityOrdered, BigDecimal unitCost,
                              BigDecimal taxRate) {
    }
