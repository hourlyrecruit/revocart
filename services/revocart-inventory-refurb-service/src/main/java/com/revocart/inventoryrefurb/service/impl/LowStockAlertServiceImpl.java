
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.response.LowStockAlertResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.service.LowStockAlertService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class LowStockAlertServiceImpl implements LowStockAlertService {

    private final InventoryBalanceRepository balanceRepository;

    public LowStockAlertServiceImpl(
            InventoryBalanceRepository balanceRepository) {
        this.balanceRepository = balanceRepository;
    }

    @Override
    public List<LowStockAlertResponse> getLowStockAlerts(Integer threshold) {

        if (threshold == null || threshold < 0) {
            throw new IllegalArgumentException(
                    "Stock threshold must be zero or greater"
            );
        }

        List<InventoryBalance> balances =
                balanceRepository.findLowStockBalances(threshold);

        return balances.stream()
                .map(balance -> mapToResponse(balance, threshold))
                .toList();
    }

    private LowStockAlertResponse mapToResponse(
            InventoryBalance balance,
            Integer threshold) {

        LowStockAlertResponse response =
                new LowStockAlertResponse();

        response.setInventoryBalanceId(balance.getId());
        response.setProductId(balance.getProductId());
        response.setSku(balance.getSku());
        response.setLocationId(balance.getLocationId());
        response.setProductCondition(balance.getProductCondition());

        response.setQuantityOnHand(balance.getQuantityOnHand());
        response.setQuantityReserved(balance.getQuantityReserved());
        response.setAvailableQuantity(balance.getAvailableQuantity());
        response.setThreshold(threshold);

        return response;
    }
}
