
package com.revocart.inventoryrefurb.dto.request;

import com.revocart.inventoryrefurb.entity.RefurbishmentGrade;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class CompleteRefurbishmentRequest {

    @NotNull(message = "Refurbishment grade is required")
    private RefurbishmentGrade grade;

    @NotNull(message = "Functional test result is required")
    private Boolean functionalTestPassed;

    @NotNull(message = "Safety inspection result is required")
    private Boolean safetyInspectionPassed;

    @NotNull(message = "Cosmetic inspection result is required")
    private Boolean cosmeticInspectionPassed;

    @NotNull(message = "Accessories verification result is required")
    private Boolean accessoriesVerified;

    @Size(max = 2000, message = "Repair notes cannot exceed 2000 characters")
    private String repairNotes;

    @NotBlank(message = "Inspection notes are required")
    @Size(max = 2000, message = "Inspection notes cannot exceed 2000 characters")
    private String inspectionNotes;

    public CompleteRefurbishmentRequest() {
    }

    public RefurbishmentGrade getGrade() {
        return grade;
    }

    public void setGrade(RefurbishmentGrade grade) {
        this.grade = grade;
    }

    public Boolean getFunctionalTestPassed() {
        return functionalTestPassed;
    }

    public void setFunctionalTestPassed(Boolean functionalTestPassed) {
        this.functionalTestPassed = functionalTestPassed;
    }

    public Boolean getSafetyInspectionPassed() {
        return safetyInspectionPassed;
    }

    public void setSafetyInspectionPassed(Boolean safetyInspectionPassed) {
        this.safetyInspectionPassed = safetyInspectionPassed;
    }

    public Boolean getCosmeticInspectionPassed() {
        return cosmeticInspectionPassed;
    }

    public void setCosmeticInspectionPassed(Boolean cosmeticInspectionPassed) {
        this.cosmeticInspectionPassed = cosmeticInspectionPassed;
    }

    public Boolean getAccessoriesVerified() {
        return accessoriesVerified;
    }

    public void setAccessoriesVerified(Boolean accessoriesVerified) {
        this.accessoriesVerified = accessoriesVerified;
    }

    public String getRepairNotes() {
        return repairNotes;
    }

    public void setRepairNotes(String repairNotes) {
        this.repairNotes = repairNotes;
    }

    public String getInspectionNotes() {
        return inspectionNotes;
    }

    public void setInspectionNotes(String inspectionNotes) {
        this.inspectionNotes = inspectionNotes;
    }
}
