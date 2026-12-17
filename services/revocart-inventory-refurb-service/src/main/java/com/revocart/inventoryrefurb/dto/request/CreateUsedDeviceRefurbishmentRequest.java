
package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class CreateUsedDeviceRefurbishmentRequest {

    @NotNull(message = "Used device intake ID is required")
    @Positive(message = "Used device intake ID must be positive")
    private Long usedDeviceIntakeId;

    @NotBlank(message = "Refurbishment reason is required")
    @Size(
            max = 1000,
            message = "Refurbishment reason cannot exceed 1000 characters"
    )
    private String reason;

    @Size(
            max = 150,
            message = "Technician name cannot exceed 150 characters"
    )
    private String technicianName;

    public Long getUsedDeviceIntakeId() {
        return usedDeviceIntakeId;
    }

    public void setUsedDeviceIntakeId(Long usedDeviceIntakeId) {
        this.usedDeviceIntakeId = usedDeviceIntakeId;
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
