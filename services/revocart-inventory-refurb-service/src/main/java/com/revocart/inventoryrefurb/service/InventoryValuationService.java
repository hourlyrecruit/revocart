package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.UpdateInventoryUnitCostRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryUnitCostResponse;
import com.revocart.inventoryrefurb.dto.response.InventoryValuationResponse;

public interface InventoryValuationService {

    InventoryUnitCostResponse updateUnitCost(
            Long balanceId,
            UpdateInventoryUnitCostRequest request);

    InventoryValuationResponse getInventoryValuation();
}