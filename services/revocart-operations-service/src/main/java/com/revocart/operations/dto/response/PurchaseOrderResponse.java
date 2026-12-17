package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.PurchaseOrderItemResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PurchaseOrderResponse(UUID id, String poNumber, UUID supplierId, String status,
                                        String currency, BigDecimal subtotal, BigDecimal taxAmount,
                                        BigDecimal shippingAmount, BigDecimal totalAmount,
                                        LocalDate expectedDelivery, UUID warehouseId, String notes,
                                        UUID createdBy, UUID approvedBy, Instant approvedAt, Instant createdAt,
                                        Instant updatedAt, List<PurchaseOrderItemResponse> items) {
    }
