package com.revocart.inventoryrefurb.dto.response;

import java.util.UUID;

public record ReservationItemResponse(
        UUID id,
        String lineType,
        UUID catalogProductId,
        UUID inventoryDeviceId,
        UUID stockItemId,
        UUID warehouseId,
        int quantity
) {
}
