package com.revocart.supportnotification.dto.request;

import java.util.List;
import java.util.UUID;

public record CreateReturnRequest(UUID orderId, String returnMethod, String pickupAddress, String reason,
                                  List<ReturnItemRequest> items) {
}
