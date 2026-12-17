package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class CreateRefurbishmentRequest {

    @NotNull(message = "Inventory unit ID is required")
    @Positive(message = "Inventory unit ID must be positive")
    private Long inventoryUnitId;

    @NotBlank(message = "Refurbishment reason is required")
    @Size(max = 1000, message = "Reason cannot exceed 1000 characters")
    private String reason;

    @Size(max = 150, message = "Technician name cannot exceed 150 characters")
    private String technicianName;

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

    public String getTechnicianName() {
        return technicianName;
    }

    public void setTechnicianName(String technicianName) {
        this.technicianName = technicianName;
    }
}