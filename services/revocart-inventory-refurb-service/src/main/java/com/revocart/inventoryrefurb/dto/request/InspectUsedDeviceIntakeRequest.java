
package com.revocart.inventoryrefurb.dto.request;

import com.revocart.inventoryrefurb.entity.UsedDeviceCondition;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class InspectUsedDeviceIntakeRequest {

    @NotNull(message = "Device condition is required")
    private UsedDeviceCondition deviceCondition;

    @NotNull(message = "Approval decision is required")
    private Boolean approved;

    @NotBlank(message = "Inspection notes are required")
    private String inspectionNotes;

    public UsedDeviceCondition getDeviceCondition() {
        return deviceCondition;
    }

    public void setDeviceCondition(UsedDeviceCondition deviceCondition) {
        this.deviceCondition = deviceCondition;
    }

    public Boolean getApproved() {
        return approved;
    }

    public void setApproved(Boolean approved) {
        this.approved = approved;
    }

    public String getInspectionNotes() {
        return inspectionNotes;
    }

    public void setInspectionNotes(String inspectionNotes) {
        this.inspectionNotes = inspectionNotes;
    }
}
