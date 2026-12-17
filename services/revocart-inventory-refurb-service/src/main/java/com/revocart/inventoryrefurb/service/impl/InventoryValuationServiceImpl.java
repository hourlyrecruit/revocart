package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.UpdateInventoryUnitCostRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryUnitCostResponse;
import com.revocart.inventoryrefurb.dto.response.InventoryValuationGroupResponse;
import com.revocart.inventoryrefurb.dto.response.InventoryValuationResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.service.InventoryValuationService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class InventoryValuationServiceImpl implements InventoryValuationService {

    private final InventoryBalanceRepository inventoryBalanceRepository;

    public InventoryValuationServiceImpl(
            InventoryBalanceRepository inventoryBalanceRepository) {
        this.inventoryBalanceRepository = inventoryBalanceRepository;
    }

    @Override
    public InventoryUnitCostResponse updateUnitCost(
            Long balanceId,
            UpdateInventoryUnitCostRequest request) {

        if (request == null || request.getUnitCost() == null) {
            throw new IllegalArgumentException("Unit cost is required");
        }

        if (request.getUnitCost().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Unit cost cannot be negative");
        }

        InventoryBalance balance = inventoryBalanceRepository
                .findByIdForUpdate(balanceId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Inventory balance not found: " + balanceId));

        balance.setUnitCost(request.getUnitCost().setScale(2, RoundingMode.HALF_UP));

        InventoryBalance savedBalance =
                inventoryBalanceRepository.save(balance);

        return new InventoryUnitCostResponse(
                savedBalance.getId(),
                savedBalance.getProductId(),
                savedBalance.getSku(),
                savedBalance.getLocationId(),
                savedBalance.getProductCondition().name(),
                savedBalance.getUnitCost(),
                request.getReason()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryValuationResponse getInventoryValuation() {

        List<InventoryBalance> balances =
                inventoryBalanceRepository.findAll();

        InventoryValuationResponse response =
                new InventoryValuationResponse();

        int totalBalances = balances.size();
        int totalOnHand = 0;
        int totalReserved = 0;
        int totalAvailable = 0;

        BigDecimal totalInventoryValue = BigDecimal.ZERO;
        BigDecimal totalReservedValue = BigDecimal.ZERO;
        BigDecimal totalAvailableValue = BigDecimal.ZERO;

        Map<String, ValuationAccumulator> conditionMap =
                new LinkedHashMap<>();

        Map<String, ValuationAccumulator> productMap =
                new LinkedHashMap<>();

        Map<String, ValuationAccumulator> locationMap =
                new LinkedHashMap<>();

        for (InventoryBalance balance : balances) {

            int onHand = safeQuantity(balance.getQuantityOnHand());
            int reserved = safeQuantity(balance.getQuantityReserved());
            int available = onHand - reserved;

            if (available < 0) {
                throw new IllegalStateException(
                        "Reserved quantity exceeds on-hand quantity for balance "
                                + balance.getId());
            }

            BigDecimal unitCost = balance.getUnitCost() == null
                    ? BigDecimal.ZERO
                    : balance.getUnitCost();

            BigDecimal inventoryValue = calculateValue(onHand, unitCost);
            BigDecimal reservedValue = calculateValue(reserved, unitCost);
            BigDecimal availableValue = calculateValue(available, unitCost);

            totalOnHand += onHand;
            totalReserved += reserved;
            totalAvailable += available;

            totalInventoryValue =
                    totalInventoryValue.add(inventoryValue);

            totalReservedValue =
                    totalReservedValue.add(reservedValue);

            totalAvailableValue =
                    totalAvailableValue.add(availableValue);

            String conditionName =
                    balance.getProductCondition().name();

            String productName =
                    balance.getProductId() + " - " + balance.getSku();

            String locationName =
                    String.valueOf(balance.getLocationId());

            addToGroup(conditionMap, conditionName,
                    onHand, reserved, available,
                    inventoryValue, reservedValue, availableValue);

            addToGroup(productMap, productName,
                    onHand, reserved, available,
                    inventoryValue, reservedValue, availableValue);

            addToGroup(locationMap, locationName,
                    onHand, reserved, available,
                    inventoryValue, reservedValue, availableValue);
        }

        response.setTotalBalances(totalBalances);
        response.setTotalQuantityOnHand(totalOnHand);
        response.setTotalQuantityReserved(totalReserved);
        response.setTotalAvailableQuantity(totalAvailable);

        response.setTotalInventoryValue(round(totalInventoryValue));
        response.setTotalReservedValue(round(totalReservedValue));
        response.setTotalAvailableValue(round(totalAvailableValue));

        response.setConditionWise(toResponseList(conditionMap));
        response.setProductWise(toResponseList(productMap));
        response.setLocationWise(toResponseList(locationMap));

        return response;
    }

    private void addToGroup(
            Map<String, ValuationAccumulator> map,
            String groupName,
            int onHand,
            int reserved,
            int available,
            BigDecimal inventoryValue,
            BigDecimal reservedValue,
            BigDecimal availableValue) {

        ValuationAccumulator accumulator =
                map.computeIfAbsent(
                        groupName,
                        key -> new ValuationAccumulator());

        accumulator.quantityOnHand += onHand;
        accumulator.quantityReserved += reserved;
        accumulator.availableQuantity += available;

        accumulator.inventoryValue =
                accumulator.inventoryValue.add(inventoryValue);

        accumulator.reservedValue =
                accumulator.reservedValue.add(reservedValue);

        accumulator.availableValue =
                accumulator.availableValue.add(availableValue);
    }

    private List<InventoryValuationGroupResponse> toResponseList(
            Map<String, ValuationAccumulator> map) {

        List<InventoryValuationGroupResponse> responses =
                new ArrayList<>();

        map.forEach((groupName, value) ->
                responses.add(new InventoryValuationGroupResponse(
                        groupName,
                        value.quantityOnHand,
                        value.quantityReserved,
                        value.availableQuantity,
                        round(value.inventoryValue),
                        round(value.reservedValue),
                        round(value.availableValue)
                ))
        );

        return responses;
    }

    private BigDecimal calculateValue(int quantity, BigDecimal unitCost) {
        return unitCost.multiply(BigDecimal.valueOf(quantity));
    }

    private BigDecimal round(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private int safeQuantity(Integer quantity) {
        return quantity == null ? 0 : quantity;
    }

    private static class ValuationAccumulator {

        private int quantityOnHand;
        private int quantityReserved;
        private int availableQuantity;

        private BigDecimal inventoryValue = BigDecimal.ZERO;
        private BigDecimal reservedValue = BigDecimal.ZERO;
        private BigDecimal availableValue = BigDecimal.ZERO;
    }
}