package com.revocart.inventoryrefurb.dto.response;

import java.math.BigDecimal;

public class InventoryValuationGroupResponse {

    private String groupName;
    private Integer quantityOnHand;
    private Integer quantityReserved;
    private Integer availableQuantity;
    private BigDecimal inventoryValue;
    private BigDecimal reservedValue;
    private BigDecimal availableValue;

    public InventoryValuationGroupResponse() {
    }

    public InventoryValuationGroupResponse(
            String groupName,
            Integer quantityOnHand,
            Integer quantityReserved,
            Integer availableQuantity,
            BigDecimal inventoryValue,
            BigDecimal reservedValue,
            BigDecimal availableValue) {
        this.groupName = groupName;
        this.quantityOnHand = quantityOnHand;
        this.quantityReserved = quantityReserved;
        this.availableQuantity = availableQuantity;
        this.inventoryValue = inventoryValue;
        this.reservedValue = reservedValue;
        this.availableValue = availableValue;
    }

    public String getGroupName() {
        return groupName;
    }

    public Integer getQuantityOnHand() {
        return quantityOnHand;
    }

    public Integer getQuantityReserved() {
        return quantityReserved;
    }

    public Integer getAvailableQuantity() {
        return availableQuantity;
    }

    public BigDecimal getInventoryValue() {
        return inventoryValue;
    }

    public BigDecimal getReservedValue() {
        return reservedValue;
    }

    public BigDecimal getAvailableValue() {
        return availableValue;
    }
}