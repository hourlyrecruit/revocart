package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.ProcessReturnRequest;
import com.revocart.inventoryrefurb.dto.request.ReturnInspectionRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryReturnResponse;
import com.revocart.inventoryrefurb.entity.ReturnInspectionStatus;

import java.util.List;

public interface InventoryReturnService {

    // Register a returned product
    InventoryReturnResponse receiveReturn(ProcessReturnRequest request);

    // Get return details by ID
    InventoryReturnResponse getReturnById(Long returnId);

    // Get return history for an inventory unit
    List<InventoryReturnResponse> getReturnsByInventoryUnit(
            Long inventoryUnitId
    );

    // Get returns by inspection status
    List<InventoryReturnResponse> getReturnsByStatus(
            ReturnInspectionStatus status
    );

    // Inspect and approve or reject a returned product
    InventoryReturnResponse inspectReturn(
            Long returnId,
            ReturnInspectionRequest request
    );
}