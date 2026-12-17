
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.CreateInventoryReservationRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryReservationResponse;

import java.util.List;

public interface InventoryReservationService {

    InventoryReservationResponse reserveStock(
            CreateInventoryReservationRequest request
    );

    InventoryReservationResponse getReservationById(Long id);

    List<InventoryReservationResponse> getReservationsByOrderId(
            Long orderId
    );

    InventoryReservationResponse confirmReservation(Long id);

    InventoryReservationResponse releaseReservation(Long id);

    InventoryReservationResponse expireReservation(Long id);
}
