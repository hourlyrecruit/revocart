package com.revocart.inventoryrefurb.dto.response;

import java.math.BigDecimal;
import java.util.List;

public class InventoryValuationResponse {

    private Integer totalBalances;
    private Integer totalQuantityOnHand;
    private Integer totalQuantityReserved;
    private Integer totalAvailableQuantity;

    private BigDecimal totalInventoryValue;
    private BigDecimal totalReservedValue;
    private BigDecimal totalAvailableValue;

    private List<InventoryValuationGroupResponse> conditionWise;
    private List<InventoryValuationGroupResponse> productWise;
    private List<InventoryValuationGroupResponse> locationWise;

    public InventoryValuationResponse() {
    }

    public Integer getTotalBalances() {
        return totalBalances;
    }

    public void setTotalBalances(Integer totalBalances) {
        this.totalBalances = totalBalances;
    }

    public Integer getTotalQuantityOnHand() {
        return totalQuantityOnHand;
    }

    public void setTotalQuantityOnHand(Integer totalQuantityOnHand) {
        this.totalQuantityOnHand = totalQuantityOnHand;
    }

    public Integer getTotalQuantityReserved() {
        return totalQuantityReserved;
    }

    public void setTotalQuantityReserved(Integer totalQuantityReserved) {
        this.totalQuantityReserved = totalQuantityReserved;
    }

    public Integer getTotalAvailableQuantity() {
        return totalAvailableQuantity;
    }

    public void setTotalAvailableQuantity(Integer totalAvailableQuantity) {
        this.totalAvailableQuantity = totalAvailableQuantity;
    }

    public BigDecimal getTotalInventoryValue() {
        return totalInventoryValue;
    }

    public void setTotalInventoryValue(BigDecimal totalInventoryValue) {
        this.totalInventoryValue = totalInventoryValue;
    }

    public BigDecimal getTotalReservedValue() {
        return totalReservedValue;
    }

    public void setTotalReservedValue(BigDecimal totalReservedValue) {
        this.totalReservedValue = totalReservedValue;
    }

    public BigDecimal getTotalAvailableValue() {
        return totalAvailableValue;
    }

    public void setTotalAvailableValue(BigDecimal totalAvailableValue) {
        this.totalAvailableValue = totalAvailableValue;
    }

    public List<InventoryValuationGroupResponse> getConditionWise() {
        return conditionWise;
    }

    public void setConditionWise(List<InventoryValuationGroupResponse> conditionWise) {
        this.conditionWise = conditionWise;
    }

    public List<InventoryValuationGroupResponse> getProductWise() {
        return productWise;
    }

    public void setProductWise(List<InventoryValuationGroupResponse> productWise) {
        this.productWise = productWise;
    }

    public List<InventoryValuationGroupResponse> getLocationWise() {
        return locationWise;
    }

    public void setLocationWise(List<InventoryValuationGroupResponse> locationWise) {
        this.locationWise = locationWise;
    }
}