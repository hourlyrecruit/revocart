package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public class UpdateInventoryUnitCostRequest {

    @NotNull(message = "Unit cost is required")
    @DecimalMin(value = "0.00", message = "Unit cost cannot be negative")
    @Digits(integer = 12, fraction = 2, message = "Unit cost supports up to 2 decimal places")
    private BigDecimal unitCost;

    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    private String reason;

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public void setUnitCost(BigDecimal unitCost) {
        this.unitCost = unitCost;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}