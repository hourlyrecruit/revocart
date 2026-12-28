package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to create a shipment.")
public record CreateShipmentRequest(
        @Schema(description = "Store ID that fulfills the shipment.") UUID storeId,
        @Schema(description = "Fulfillment type.") String fulfillmentType,
        @Schema(description = "Courier provider name.") String courierProvider,
        @Schema(description = "Tracking number.") String trackingNumber,
        @Schema(description = "Shipping fee.") BigDecimal shippingFee,
        @Schema(description = "Shipping subsidy amount.") BigDecimal subsidyAmount,
        @Schema(description = "Order items in the shipment.") List<FulfillmentItemRequest> items) {
}
