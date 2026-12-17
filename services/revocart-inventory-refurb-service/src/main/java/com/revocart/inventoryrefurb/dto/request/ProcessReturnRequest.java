package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class ProcessReturnRequest {

    @NotNull(message = "Inventory unit ID is required")
    @Positive(message = "Inventory unit ID must be positive")
    private Long inventoryUnitId;

    @NotBlank(message = "Return reason is required")
    private String reason;

    public Long getInventoryUnitId() {
        return inventoryUnitId;
    }

    public void setInventoryUnitId(Long inventoryUnitId) {
        this.inventoryUnitId = inventoryUnitId;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}