package com.revocart.inventoryrefurb.dto.request;

import java.util.UUID;

public record ApproveRequest(UUID catalogProductId, String sku) {
}
