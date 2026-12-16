package com.revocart.orderfulfillment.dto.request;

import java.util.List;

public record CancelItemsRequest(String reason, List<FulfillmentItemRequest> items) {
}
