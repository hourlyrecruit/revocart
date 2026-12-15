package com.revocart.orderfulfillment.dto.response;
import java.math.BigDecimal;
import java.util.UUID;
public record OrderItemResponse(UUID id, UUID productId, String sku, String titleSnapshot,
 String productType, String refurbishmentGrade, int quantity, BigDecimal unitPrice,
 BigDecimal discountAmount, BigDecimal lineTotal) {}
