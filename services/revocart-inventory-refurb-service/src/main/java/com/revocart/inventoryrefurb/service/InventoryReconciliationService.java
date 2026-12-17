
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.InventoryReconciliationRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryReconciliationResponse;

import java.util.List;

public interface InventoryReconciliationService {

    // Reconcile physical stock with system stock
    InventoryReconciliationResponse reconcileInventory(
            InventoryReconciliationRequest request
    );

    // Retrieve reconciliation by ID
    InventoryReconciliationResponse getReconciliationById(Long id);

    // Retrieve reconciliation history for an inventory balance
    List<InventoryReconciliationResponse> getReconciliationHistory(
            Long inventoryBalanceId
    );

    // Retrieve all reconciliation records
    List<InventoryReconciliationResponse> getAllReconciliations();

}
