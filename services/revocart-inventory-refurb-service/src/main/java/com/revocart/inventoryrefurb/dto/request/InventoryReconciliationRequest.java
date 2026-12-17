
package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public class InventoryReconciliationRequest {

    @NotNull(message = "Inventory balance ID is required")
    private Long inventoryBalanceId;

    @NotNull(message = "Physical quantity is required")
    @PositiveOrZero(message = "Physical quantity cannot be negative")
    private Integer physicalQuantity;

    @Size(max = 1000, message = "Reason cannot exceed 1000 characters")
    private String reason;

    public InventoryReconciliationRequest() {
    }

    public Long getInventoryBalanceId() {
        return inventoryBalanceId;
    }

    public void setInventoryBalanceId(Long inventoryBalanceId) {
        this.inventoryBalanceId = inventoryBalanceId;
    }

    public Integer getPhysicalQuantity() {
        return physicalQuantity;
    }

    public void setPhysicalQuantity(Integer physicalQuantity) {
        this.physicalQuantity = physicalQuantity;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
