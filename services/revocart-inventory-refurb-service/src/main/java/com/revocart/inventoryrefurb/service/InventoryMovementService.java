
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.response.InventoryMovementResponse;
import com.revocart.inventoryrefurb.entity.StockMovementType;

import java.util.List;

public interface InventoryMovementService {

    InventoryMovementResponse getMovementById(Long id);

    List<InventoryMovementResponse> getAllMovements();

    List<InventoryMovementResponse> getMovementsByInventoryBalanceId(
            Long inventoryBalanceId
    );

    List<InventoryMovementResponse> getMovementsByType(
            StockMovementType movementType
    );

    List<InventoryMovementResponse> getMovementsByReferenceId(
            String referenceId
    );

    List<InventoryMovementResponse> getMovementsByBalanceAndType(
            Long inventoryBalanceId,
            StockMovementType movementType
    );
}
