package com.revocart.operations.dto.request;

import com.revocart.operations.dto.response.ReceiptItem;
import java.util.List;

public record ReceiveRequest(String idempotencyKey, String notes, List<ReceiptItem> items) {
    }
