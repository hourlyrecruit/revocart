
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.AddInventoryRequest;
import com.revocart.inventoryrefurb.dto.request.AdjustInventoryRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryBalanceResponse;

import java.util.List;

public interface InventoryService {

    InventoryBalanceResponse addStock(AddInventoryRequest request);

    InventoryBalanceResponse getInventoryById(Long id);

    List<InventoryBalanceResponse> getInventoryByProductId(Long productId);

    List<InventoryBalanceResponse> getInventoryBySku(String sku);

    List<InventoryBalanceResponse> getInventoryByLocationId(Long locationId);

    InventoryBalanceResponse adjustStock(
            Long inventoryBalanceId,
            AdjustInventoryRequest request
    );
}
