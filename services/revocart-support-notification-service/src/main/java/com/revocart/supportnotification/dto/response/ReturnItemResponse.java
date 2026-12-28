package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Returned item details.")
public record ReturnItemResponse(
        @Schema(description = "Return item ID.")
        UUID id,
        @Schema(description = "Order item ID.")
        UUID orderItemId,
        @Schema(description = "Product ID.")
        UUID productId,
        @Schema(description = "Product category ID.")
        UUID categoryId,
        @Schema(description = "Returned quantity.")
        int quantity,
        @Schema(description = "Ordered quantity.")
        int orderQuantity,
        @Schema(description = "Order line total.")
        BigDecimal lineTotal,
        @Schema(description = "Return policy ID.")
        UUID policyId,
        @Schema(description = "Return policy version.")
        int policyVersion,
        @Schema(description = "Inspection result for the item.")
        String inspectionResult,
        @Schema(description = "Inspection note for the item.")
        String inspectionNote,
        @Schema(description = "Refund amount for the item.")
        BigDecimal refundAmount) {
}
