package com.revocart.operations.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record PurchaseOrderItemResponse(UUID id, UUID productId, String sku, String description,
                                            String deviceCategory, String brand, String model,
                                            String conditionGrade, int quantityOrdered, int quantityReceived,
                                            BigDecimal unitCost, BigDecimal taxRate, BigDecimal lineTotal) {
    }
