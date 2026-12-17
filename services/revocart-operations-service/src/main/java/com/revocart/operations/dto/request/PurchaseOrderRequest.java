package com.revocart.operations.dto.request;

import com.revocart.operations.dto.request.ItemRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PurchaseOrderRequest(UUID supplierId, String currency, BigDecimal shippingAmount,
                                       String expectedDelivery, UUID warehouseId, String notes,
                                       List<ItemRequest> items) {
    }
