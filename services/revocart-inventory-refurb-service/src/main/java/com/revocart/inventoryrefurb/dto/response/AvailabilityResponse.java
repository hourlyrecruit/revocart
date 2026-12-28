package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Product availability details.")
public record AvailabilityResponse(
        @Schema(description = "Catalog product ID.") UUID catalogProductId,
        @Schema(description = "Store ID.") UUID storeId,
        @Schema(description = "Total available units.") long availableUnits,
        @Schema(description = "Total reserved units.") long reservedUnits,
        @Schema(description = "Total tracked units.") long totalTrackedUnits,
        @Schema(description = "Available serialized device units.") long serializedAvailableUnits,
        @Schema(description = "Reserved serialized device units.") long serializedReservedUnits,
        @Schema(description = "Quantity stock on hand.") long quantityOnHandUnits,
        @Schema(description = "Quantity stock reserved.") long quantityReservedUnits,
        @Schema(description = "Quantity stock available.") long quantityAvailableUnits,
        @Schema(description = "Inventory model.") String inventoryModel,
        @Schema(description = "True if the product can be purchased.") boolean purchasable
) {
}
