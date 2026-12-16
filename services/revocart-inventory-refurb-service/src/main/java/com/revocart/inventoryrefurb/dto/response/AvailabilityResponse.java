package com.revocart.inventoryrefurb.dto.response;

import java.util.UUID;

public record AvailabilityResponse(
        UUID catalogProductId,
        UUID storeId,
        long availableUnits,
        long reservedUnits,
        long totalTrackedUnits,
        long serializedAvailableUnits,
        long serializedReservedUnits,
        long quantityOnHandUnits,
        long quantityReservedUnits,
        long quantityAvailableUnits,
        String inventoryModel,
        boolean purchasable
) {
}
