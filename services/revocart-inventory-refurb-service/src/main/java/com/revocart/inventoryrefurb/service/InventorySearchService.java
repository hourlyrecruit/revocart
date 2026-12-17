
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.InventorySearchRequest;
import com.revocart.inventoryrefurb.dto.response.InventorySearchPageResponse;

public interface InventorySearchService {

    InventorySearchPageResponse searchInventory(
            InventorySearchRequest request
    );
}
