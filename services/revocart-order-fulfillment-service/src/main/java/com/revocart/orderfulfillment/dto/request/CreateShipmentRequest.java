package com.revocart.orderfulfillment.dto.request;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreateShipmentRequest(UUID storeId, String fulfillmentType, String courierProvider,
                                    String trackingNumber, BigDecimal shippingFee, BigDecimal subsidyAmount,
                                    List<FulfillmentItemRequest> items) {
}
