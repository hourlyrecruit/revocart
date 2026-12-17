
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.RegisterInventoryUnitRequest;
import com.revocart.inventoryrefurb.dto.request.UpdateInventoryUnitStatusRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryUnitResponse;

import java.util.List;

public interface InventoryUnitService {

    InventoryUnitResponse registerUnit(RegisterInventoryUnitRequest request);

    InventoryUnitResponse getUnitById(Long id);

    List<InventoryUnitResponse> getUnitsByInventoryBalanceId(
            Long inventoryBalanceId
    );

    InventoryUnitResponse getUnitBySerialNumber(String serialNumber);

    InventoryUnitResponse getUnitByImei(String imei);

    InventoryUnitResponse updateUnitStatus(
            Long id,
            UpdateInventoryUnitStatusRequest request
    );
}
