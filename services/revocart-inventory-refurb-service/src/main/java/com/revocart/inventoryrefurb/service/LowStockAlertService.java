
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.response.LowStockAlertResponse;

import java.util.List;

public interface LowStockAlertService {

    List<LowStockAlertResponse> getLowStockAlerts(Integer threshold);

}
