package com.revocart.operations.dto.response;

import java.util.UUID;

public record ReceiptItem(UUID purchaseOrderItemId, Integer quantityReceived) {
    }
